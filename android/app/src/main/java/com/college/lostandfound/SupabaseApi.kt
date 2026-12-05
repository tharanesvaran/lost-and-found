package com.college.lostandfound

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

data class RawDoc(
    val id: String,
    val data: JSONObject
)

class SupabaseApi(private val context: Context) {

    companion object {
        const val SUPABASE_URL = "https://dhmcmhujsqanxketrjhw.supabase.co"
        const val ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6ImRobWNtaHVqc3FhbnhrZXRyamh3Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTM5NDM5MDIsImV4cCI6MjEwOTUxOTkwMn0.TvsdFWUhMSmuM9dvBlI_cVdgaWtMfWftPY4UODahfcg"
        const val REDIRECT_BRIDGE_URL = "https://lost-and-found-khaki-seven.vercel.app/?app_auth=1"
        private const val PREFS = "lf_native_auth"
    }

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Volatile
    var session: AuthUser? = loadSavedSession()
        private set

    fun buildGoogleOAuthUrl(): String {
        val encRedirect = URLEncoder.encode(REDIRECT_BRIDGE_URL, "UTF-8")
        return "$SUPABASE_URL/auth/v1/authorize?provider=google&redirect_to=$encRedirect&prompt=select_account"
    }

    private fun saveSession(u: AuthUser?) {
        session = u
        if (u == null) {
            prefs.edit().clear().apply()
        } else {
            prefs.edit()
                .putString("uid", u.uid)
                .putString("name", u.name)
                .putString("email", u.email)
                .putString("access", u.accessToken)
                .putString("refresh", u.refreshToken)
                .putLong("exp", u.expiresAtMs)
                .apply()
        }
    }

    private fun loadSavedSession(): AuthUser? {
        val uid = prefs.getString("uid", null) ?: return null
        val access = prefs.getString("access", null) ?: return null
        val refresh = prefs.getString("refresh", null) ?: ""
        val email = prefs.getString("email", null) ?: ""
        val name = prefs.getString("name", null) ?: email.substringBefore('@')
        val exp = prefs.getLong("exp", 0L)
        return AuthUser(uid, name, email, access, refresh, exp)
    }

    fun clearSession() = saveSession(null)

    fun saveRoleState(role: UserRole, profileReady: Boolean) {
        prefs.edit()
            .putString("role", role.name)
            .putBoolean("profile_ready", profileReady)
            .apply()
    }

    fun getSavedRole(): UserRole {
        val raw = prefs.getString("role", null) ?: return UserRole.STUDENT
        return try { UserRole.valueOf(raw) } catch (_: Exception) { UserRole.STUDENT }
    }

    fun isProfileReady(): Boolean = prefs.getBoolean("profile_ready", false)

    private fun parseQueryOrFragment(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        for (pair in raw.split('&')) {
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val k = Uri.decode(pair.substring(0, idx))
                val v = Uri.decode(pair.substring(idx + 1))
                map[k] = v
            }
        }
        return map
    }

    suspend fun handleAuthCallbackUri(uri: Uri): AuthUser? {
        val frag = parseQueryOrFragment(uri.fragment)
        val query = parseQueryOrFragment(uri.encodedQuery)
        val err = frag["error_description"] ?: query["error_description"]
        if (!err.isNullOrBlank()) {
            throw IllegalStateException(err.replace('+', ' '))
        }
        val accessToken = frag["access_token"] ?: query["access_token"] ?: return null
        val refreshToken = frag["refresh_token"] ?: query["refresh_token"] ?: ""
        val expiresInSec = (frag["expires_in"] ?: query["expires_in"])?.toLongOrNull() ?: 3600L
        val userObj = fetchAuthUser(accessToken)
        val uid = userObj.optString("id")
        val email = userObj.optString("email")
        val meta = userObj.optJSONObject("user_metadata")
        val fullName = meta?.optString("full_name")?.takeIf { it.isNotBlank() }
            ?: meta?.optString("name")?.takeIf { it.isNotBlank() }
            ?: email.substringBefore('@').ifBlank { "User" }
        val user = AuthUser(
            uid = uid,
            name = fullName,
            email = email,
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAtMs = System.currentTimeMillis() + (expiresInSec * 1000L)
        )
        saveSession(user)
        return user
    }

    suspend fun ensureValidToken(): String {
        val cur = session ?: throw IllegalStateException("Not signed in")
        if (System.currentTimeMillis() < cur.expiresAtMs - 60_000L) {
            return cur.accessToken
        }
        if (cur.refreshToken.isBlank()) return cur.accessToken
        return withContext(Dispatchers.IO) {
            val body = JSONObject().put("refresh_token", cur.refreshToken).toString()
            val resp = rawRequest("POST", "$SUPABASE_URL/auth/v1/token?grant_type=refresh_token", body, null)
            val json = JSONObject(resp)
            val newAccess = json.optString("access_token")
            if (newAccess.isBlank()) throw IllegalStateException("Session expired. Please sign in again.")
            val newRefresh = json.optString("refresh_token").ifBlank { cur.refreshToken }
            val expiresIn = json.optLong("expires_in", 3600L)
            val updated = cur.copy(
                accessToken = newAccess,
                refreshToken = newRefresh,
                expiresAtMs = System.currentTimeMillis() + expiresIn * 1000L
            )
            saveSession(updated)
            newAccess
        }
    }

    private suspend fun fetchAuthUser(accessToken: String): JSONObject = withContext(Dispatchers.IO) {
        val resp = rawRequest("GET", "$SUPABASE_URL/auth/v1/user", null, accessToken)
        JSONObject(resp)
    }

    suspend fun signOutRemote() {
        val tok = session?.accessToken
        clearSession()
        if (!tok.isNullOrBlank()) {
            try {
                withContext(Dispatchers.IO) {
                    rawRequest("POST", "$SUPABASE_URL/auth/v1/logout", "{}", tok)
                }
            } catch (_: Exception) {
            }
        }
    }

    fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(20)

    suspend fun getCollection(col: String, eqField: String? = null, eqVal: String? = null): List<RawDoc> =
        withContext(Dispatchers.IO) {
            val tok = ensureValidToken()
            val encCol = URLEncoder.encode(col, "UTF-8")
            val sb = StringBuilder("$SUPABASE_URL/rest/v1/docs?col=eq.$encCol&select=id,data")
            if (!eqField.isNullOrBlank() && eqVal != null) {
                val encVal = URLEncoder.encode(eqVal, "UTF-8")
                sb.append("&data->>$eqField=eq.$encVal")
            }
            val resp = rawRequest("GET", sb.toString(), null, tok)
            val arr = JSONArray(resp)
            val out = ArrayList<RawDoc>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                out.add(RawDoc(obj.getString("id"), obj.optJSONObject("data") ?: JSONObject()))
            }
            out
        }

    suspend fun getDoc(col: String, id: String): RawDoc? = withContext(Dispatchers.IO) {
        val tok = ensureValidToken()
        val encCol = URLEncoder.encode(col, "UTF-8")
        val encId = URLEncoder.encode(id, "UTF-8")
        val resp = rawRequest("GET", "$SUPABASE_URL/rest/v1/docs?col=eq.$encCol&id=eq.$encId&select=id,data", null, tok)
        val arr = JSONArray(resp)
        if (arr.length() == 0) null
        else {
            val obj = arr.getJSONObject(0)
            RawDoc(obj.getString("id"), obj.optJSONObject("data") ?: JSONObject())
        }
    }

    suspend fun setDoc(col: String, id: String, data: JSONObject) = withContext(Dispatchers.IO) {
        val tok = ensureValidToken()
        val payload = JSONObject()
            .put("col", col)
            .put("id", id)
            .put("data", data)
        rawRequest(
            method = "POST",
            urlStr = "$SUPABASE_URL/rest/v1/docs?on_conflict=col,id",
            body = payload.toString(),
            token = tok,
            extraHeaders = mapOf("Prefer" to "resolution=merge-duplicates,return=minimal")
        )
        Unit
    }

    suspend fun updateDoc(col: String, id: String, patch: JSONObject) = withContext(Dispatchers.IO) {
        val existing = getDoc(col, id)?.data ?: JSONObject()
        val merged = JSONObject(existing.toString())
        val keys = patch.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            merged.put(k, patch.get(k))
        }
        setDoc(col, id, merged)
    }

    suspend fun deleteDoc(col: String, id: String) = withContext(Dispatchers.IO) {
        val tok = ensureValidToken()
        val encCol = URLEncoder.encode(col, "UTF-8")
        val encId = URLEncoder.encode(id, "UTF-8")
        rawRequest("DELETE", "$SUPABASE_URL/rest/v1/docs?col=eq.$encCol&id=eq.$encId", null, tok)
        Unit
    }

    suspend fun putMapEntry(col: String, uid: String, key: String, value: Any) {
        val existing = getDoc(col, uid)?.data ?: JSONObject()
        val updated = JSONObject(existing.toString())
        updated.put(key, value)
        setDoc(col, uid, updated)
    }

    private fun rawRequest(
        method: String,
        urlStr: String,
        body: String?,
        token: String?,
        extraHeaders: Map<String, String> = emptyMap()
    ): String {
        val url = URL(urlStr)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("apikey", ANON_KEY)
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            if (!token.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $token")
            }
            extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            if (body != null && (method == "POST" || method == "PUT" || method == "PATCH")) {
                conn.doOutput = true
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val text = stream?.use { s ->
                BufferedReader(InputStreamReader(s, Charsets.UTF_8)).readText()
            } ?: ""
            if (code !in 200..299) {
                val msg = try {
                    val eo = JSONObject(text)
                    eo.optString("message").ifBlank { eo.optString("error_description") }.ifBlank { eo.optString("error") }.ifBlank { text }
                } catch (_: Exception) {
                    text.ifBlank { "HTTP $code" }
                }
                throw IllegalStateException(msg)
            }
            return text
        } finally {
            conn.disconnect()
        }
    }
}
