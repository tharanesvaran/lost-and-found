package com.college.lostandfound

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Persistent foreground listener connected directly to Supabase Realtime (Phoenix WebSockets).
 * Delivers instant (~1s) notifications using only Supabase even when the app UI is closed or
 * minimized, without requiring Firebase or third-party push servers.
 */
class SupabaseRealtimeService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refSeq = AtomicInteger(1)

    private val wsClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .pingInterval(25, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .connectTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    private var activeSocket: WebSocket? = null

    @Volatile
    private var running = false

    @Volatile
    private var lastSentToken: String = ""

    private var connectionLoopJob: Job? = null
    private var heartbeatJob: Job? = null
    private var syncDebounceJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notifications = NotificationHelper(this)
        notifications.createChannel()
        val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        try {
            ServiceCompat.startForeground(
                this,
                NotificationHelper.SERVICE_NOTIF_ID,
                notifications.buildServiceNotification(),
                fgType
            )
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }

        val api = SupabaseApi(this)
        val shouldRun = intent?.action != ACTION_STOP &&
            notifications.isEnabled() &&
            notifications.isInstantRealtimeEnabled() &&
            api.session != null &&
            api.isProfileReady()

        if (!shouldRun) {
            running = false
            closeSocketOnly()
            stopSelf()
            return START_NOT_STICKY
        }

        if (!running) {
            running = true
            startConnectionLoop()
        }
        return START_STICKY
    }

    private fun startConnectionLoop() {
        connectionLoopJob?.cancel()
        connectionLoopJob = serviceScope.launch {
            var backoffMs = 3_000L
            while (isActive && running) {
                val api = SupabaseApi(applicationContext)
                val notifications = NotificationHelper(applicationContext)
                if (!notifications.isEnabled() || !notifications.isInstantRealtimeEnabled() || api.session == null || !api.isProfileReady()) {
                    running = false
                    stopSelf()
                    break
                }

                try {
                    val token = api.ensureValidToken()
                    lastSentToken = token
                    val connected = openSocketAndWait(token)
                    if (connected) {
                        backoffMs = 3_000L
                    }
                } catch (_: IllegalStateException) {
                    // Refresh token expired / user signed out
                    running = false
                    stopSelf()
                    break
                } catch (_: Exception) {
                }

                if (running && isActive) {
                    delay(backoffMs)
                    backoffMs = minOf(backoffMs * 2L, 30_000L)
                }
            }
        }
    }

    private suspend fun openSocketAndWait(token: String): Boolean {
        val closeSignal = kotlinx.coroutines.CompletableDeferred<Boolean>()
        var didConnect = false
        val wsUrl = SupabaseApi.SUPABASE_URL.replace("https://", "wss://") +
            "/realtime/v1/websocket?apikey=${SupabaseApi.ANON_KEY}&vsn=1.0.0"

        val req = Request.Builder().url(wsUrl).build()
        val socket = wsClient.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                didConnect = true
                val joinMsg = buildJoinFrame(token)
                webSocket.send(joinMsg)
                startHeartbeatLoop(webSocket)
                scheduleSync(immediate = true)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val frame = JSONObject(text)
                    val ev = frame.optString("event")
                    if (ev == "postgres_changes") {
                        scheduleSync(immediate = false)
                    } else if (ev == "phx_reply" && frame.optString("topic") == REALTIME_TOPIC) {
                        val status = frame.optJSONObject("payload")?.optString("status")
                        if (status == "error") {
                            webSocket.close(1000, "reauth")
                        }
                    }
                } catch (_: Exception) {
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                heartbeatJob?.cancel()
                if (!closeSignal.isCompleted) closeSignal.complete(didConnect)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                heartbeatJob?.cancel()
                if (!closeSignal.isCompleted) closeSignal.complete(didConnect)
            }
        })
        activeSocket = socket

        val res = try {
            closeSignal.await()
        } finally {
            heartbeatJob?.cancel()
            activeSocket = null
        }
        return res
    }

    private fun buildJoinFrame(token: String): String {
        val changeFilter = JSONObject()
            .put("event", "*")
            .put("schema", "public")
            .put("table", "docs")
        val config = JSONObject()
            .put("broadcast", JSONObject().put("self", false))
            .put("presence", JSONObject().put("key", ""))
            .put("postgres_changes", JSONArray().put(changeFilter))
        val payload = JSONObject()
            .put("config", config)
            .put("access_token", token)
        return JSONObject()
            .put("topic", REALTIME_TOPIC)
            .put("event", "phx_join")
            .put("payload", payload)
            .put("ref", refSeq.getAndIncrement().toString())
            .toString()
    }

    private fun startHeartbeatLoop(webSocket: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = serviceScope.launch {
            while (isActive && running) {
                delay(25_000L)
                val hb = JSONObject()
                    .put("topic", "phoenix")
                    .put("event", "heartbeat")
                    .put("payload", JSONObject())
                    .put("ref", refSeq.getAndIncrement().toString())
                    .toString()
                if (!webSocket.send(hb)) break

                // Keep realtime RLS token fresh when Supabase refreshes the 1h JWT
                try {
                    val freshToken = SupabaseApi(applicationContext).ensureValidToken()
                    if (freshToken != lastSentToken) {
                        lastSentToken = freshToken
                        val authUpdate = JSONObject()
                            .put("topic", REALTIME_TOPIC)
                            .put("event", "access_token")
                            .put("payload", JSONObject().put("access_token", freshToken))
                            .put("ref", refSeq.getAndIncrement().toString())
                            .toString()
                        webSocket.send(authUpdate)
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun scheduleSync(immediate: Boolean) {
        syncDebounceJob?.cancel()
        syncDebounceJob = serviceScope.launch {
            if (!immediate) delay(350L)
            if (!running) return@launch
            if (LiveRealtimeBus.isUiActive) {
                LiveRealtimeBus.notifyUiOfDbChange()
            } else {
                try {
                    NotifEvaluator.syncBackgroundAndNotify(applicationContext)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun closeSocketOnly() {
        heartbeatJob?.cancel()
        syncDebounceJob?.cancel()
        try {
            activeSocket?.close(1000, "stopped")
        } catch (_: Exception) {
        }
        activeSocket = null
    }

    override fun onDestroy() {
        running = false
        connectionLoopJob?.cancel()
        closeSocketOnly()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val REALTIME_TOPIC = "realtime:lf-docs"
        private const val ACTION_START = "com.college.lostandfound.action.START_REALTIME"
        private const val ACTION_STOP = "com.college.lostandfound.action.STOP_REALTIME"

        fun syncServiceState(context: Context) {
            val appCtx = context.applicationContext
            val notifications = NotificationHelper(appCtx)
            val api = SupabaseApi(appCtx)
            val enabled = notifications.isEnabled() &&
                notifications.isInstantRealtimeEnabled() &&
                api.session != null &&
                api.isProfileReady()

            if (enabled) {
                try {
                    val intent = Intent(appCtx, SupabaseRealtimeService::class.java).setAction(ACTION_START)
                    ContextCompat.startForegroundService(appCtx, intent)
                } catch (_: Exception) {
                }
            } else {
                stop(appCtx)
            }
        }

        fun stop(context: Context) {
            try {
                context.applicationContext.stopService(Intent(context.applicationContext, SupabaseRealtimeService::class.java))
            } catch (_: Exception) {
            }
        }
    }
}
