package com.college.lostandfound

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.util.concurrent.atomic.AtomicInteger

class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_ID = "lost_and_found_channel"
        const val SERVICE_CHANNEL_ID = "lost_and_found_live_service"
        const val SERVICE_NOTIF_ID = 9001
        private const val PREF_FILE = "lf_native_prefs"
        private const val KEY_NOTIFS = "lf_notifs_enabled"
        private const val KEY_INSTANT_REALTIME = "lf_instant_realtime"
        private const val KEY_DARK = "lf_dark_theme"
        private val notifIdSeq = AtomicInteger(1000)
    }

    private val prefs = context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)

    fun isEnabled(): Boolean = prefs.getBoolean(KEY_NOTIFS, true)

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFS, enabled).apply()
    }

    fun isInstantRealtimeEnabled(): Boolean = prefs.getBoolean(KEY_INSTANT_REALTIME, true)

    fun setInstantRealtimeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_INSTANT_REALTIME, enabled).apply()
    }

    fun isDarkTheme(): Boolean = prefs.getBoolean(KEY_DARK, false)

    fun setDarkTheme(dark: Boolean) {
        prefs.edit().putBoolean(KEY_DARK, dark).apply()
    }

    fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Lost & Found Notifications",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts for lost/found reports, matches, OTP handovers, and claim updates"
                enableVibration(true)
            }
            nm.createNotificationChannel(channel)

            val serviceChannel = NotificationChannel(
                SERVICE_CHANNEL_ID,
                "Live Campus Alerts Connection",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps instant Supabase alerts active while the app is closed"
                enableVibration(false)
                setSound(null, null)
                setShowBadge(false)
            }
            nm.createNotificationChannel(serviceChannel)
        }
    }

    fun buildServiceNotification(): android.app.Notification {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            SERVICE_NOTIF_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, SERVICE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF0B9A89.toInt())
            .setContentTitle("Lost & Found Live Alerts")
            .setContentText("Connected to campus database for instant notifications")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pending)
            .build()
    }

    fun showSystemNotification(title: String, message: String, targetTab: String? = null) {
        if (!isEnabled()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (targetTab != null) putExtra("target_tab", targetTab)
        }
        val notifId = notifIdSeq.incrementAndGet()
        val pending = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF0B9A89.toInt())
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setSound(soundUri)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notifId, notif)
        } catch (_: SecurityException) {
        }
    }
}
