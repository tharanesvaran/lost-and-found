package com.college.lostandfound

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.MutableSharedFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

object LiveRealtimeBus {
    @Volatile
    var isUiActive: Boolean = false

    val liveChangeSignals = MutableSharedFlow<Long>(extraBufferCapacity = 8)

    fun notifyUiOfDbChange() {
        liveChangeSignals.tryEmit(System.currentTimeMillis())
    }
}

data class PendingAppNotification(
    val title: String,
    val body: String,
    val isAlert: Boolean,
    val targetTab: String?
)

/**
 * Thread-safe persistent tracker backed by SharedPreferences so notification
 * deduplication survives app closes, process kills, and WorkManager wakeups.
 */
class NotifTrackerStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("lf_notif_tracker", Context.MODE_PRIVATE)

    @Synchronized
    fun isInitialized(uid: String, scope: String): Boolean =
        prefs.getBoolean("init_${uid}_$scope", false)

    @Synchronized
    fun seedSet(uid: String, scope: String, ids: Collection<String>) {
        prefs.edit()
            .putBoolean("init_${uid}_$scope", true)
            .putStringSet("set_${uid}_$scope", HashSet(ids))
            .apply()
    }

    @Synchronized
    fun filterNewAndRecord(uid: String, scope: String, ids: Collection<String>): List<String> {
        val existing = prefs.getStringSet("set_${uid}_$scope", null)
        val mutable = if (existing != null) HashSet(existing) else HashSet()
        val added = ArrayList<String>()
        for (id in ids) {
            if (mutable.add(id)) added.add(id)
        }
        if (added.isNotEmpty()) {
            prefs.edit()
                .putStringSet("set_${uid}_$scope", mutable)
                .apply()
        }
        return added
    }

    @Synchronized
    fun recordSingleIfNew(uid: String, scope: String, key: String): Boolean {
        val existing = prefs.getStringSet("set_${uid}_$scope", null)
        val mutable = if (existing != null) HashSet(existing) else HashSet()
        if (!mutable.add(key)) return false
        prefs.edit()
            .putStringSet("set_${uid}_$scope", mutable)
            .apply()
        return true
    }

    @Synchronized
    fun getStatusMap(uid: String, scope: String): MutableMap<String, String> {
        val raw = prefs.getString("map_${uid}_$scope", null) ?: return HashMap()
        val map = HashMap<String, String>()
        try {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.optString(k)
            }
        } catch (_: Exception) {
        }
        return map
    }

    @Synchronized
    fun saveStatusMap(uid: String, scope: String, map: Map<String, String>, markInit: Boolean) {
        val obj = JSONObject()
        for ((k, v) in map) obj.put(k, v)
        val editor = prefs.edit().putString("map_${uid}_$scope", obj.toString())
        if (markInit) editor.putBoolean("init_${uid}_$scope", true)
        editor.apply()
    }

    @Synchronized
    fun clearUser(uid: String) {
        val editor = prefs.edit()
        for (k in prefs.all.keys) {
            if (k.contains("_${uid}_") || k == "hist_$uid") editor.remove(k)
        }
        editor.apply()
    }

    @Synchronized
    fun getHistory(uid: String): List<NotifHistoryEntry> {
        val raw = prefs.getString("hist_$uid", null) ?: return emptyList()
        val cutoff = System.currentTimeMillis() - 7L * AppConstants.DAY_MS
        val out = ArrayList<NotifHistoryEntry>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val ts = o.optLong("ts", 0L)
                if (ts >= cutoff) {
                    out.add(
                        NotifHistoryEntry(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            body = o.optString("body"),
                            isAlert = o.optBoolean("isAlert", false),
                            targetTab = o.optString("targetTab").takeIf { it.isNotBlank() },
                            ts = ts,
                            read = o.optBoolean("read", false)
                        )
                    )
                }
            }
        } catch (_: Exception) {
        }
        return out.sortedByDescending { it.ts }
    }

    @Synchronized
    fun appendHistory(uid: String, title: String, body: String, isAlert: Boolean, targetTab: String?) {
        val nowMs = System.currentTimeMillis()
        val current = getHistory(uid).toMutableList()
        // Deduplicate identical alert within 10s
        if (current.any { it.title == title && it.body == body && (nowMs - it.ts) < 10_000L }) return
        current.add(
            0,
            NotifHistoryEntry(
                id = "${nowMs}_${current.size}",
                title = title,
                body = body,
                isAlert = isAlert,
                targetTab = targetTab,
                ts = nowMs,
                read = false
            )
        )
        saveHistoryList(uid, current.take(60))
    }

    @Synchronized
    fun markAllHistoryRead(uid: String) {
        val updated = getHistory(uid).map { it.copy(read = true) }
        saveHistoryList(uid, updated)
    }

    @Synchronized
    fun clearHistory(uid: String) {
        prefs.edit().remove("hist_$uid").apply()
    }

    private fun saveHistoryList(uid: String, list: List<NotifHistoryEntry>) {
        val arr = JSONArray()
        for (h in list) {
            arr.put(
                JSONObject()
                    .put("id", h.id)
                    .put("title", h.title)
                    .put("body", h.body)
                    .put("isAlert", h.isAlert)
                    .put("targetTab", h.targetTab ?: "")
                    .put("ts", h.ts)
                    .put("read", h.read)
            )
        }
        prefs.edit().putString("hist_$uid", arr.toString()).apply()
    }
}

object SupabaseParsers {

    fun parseProfile(id: String, d: JSONObject, fallbackUid: String): UserProfile = UserProfile(
        uid = d.optString("uid").ifBlank { fallbackUid.ifBlank { id } },
        name = d.optString("name"),
        roll = d.optString("roll"),
        dept = d.optString("dept"),
        year = d.optString("year"),
        phone = d.optString("phone"),
        email = d.optString("email"),
        photo = d.optString("photo"),
        role = d.optString("role"),
        notifsEnabled = d.optBoolean("notifsEnabled", true),
        at = d.optLong("at", 0L)
    )

    fun parseFoundItem(id: String, d: JSONObject): FoundItem = FoundItem(
        id = d.optString("id").ifBlank { id },
        cat = d.optString("cat"),
        desc = d.optString("desc"),
        loc = d.optString("loc"),
        date = d.optString("date"),
        foundAt = d.optLong("foundAt", 0L),
        holdDays = d.optInt("holdDays", 45),
        expiresAt = d.optLong("expiresAt", 0L),
        status = d.optString("status", "unclaimed"),
        x = d.optInt("x", 0).takeIf { it > 0 },
        y = d.optInt("y", 0).takeIf { it > 0 },
        privateNote = d.optString("privateNote"),
        finder = d.optString("finder"),
        finderUid = d.optString("finderUid"),
        storage = d.optString("storage"),
        locked = d.optBoolean("locked", false),
        sensitive = d.optBoolean("sensitive", false),
        q1 = d.optString("q1"),
        a1 = d.optString("a1"),
        q2 = d.optString("q2"),
        a2 = d.optString("a2"),
        disposition = d.optString("disposition"),
        loggedBy = d.optString("loggedBy"),
        returnLogged = d.optBoolean("returnLogged", false)
    )

    fun parseLostReport(docId: String, d: JSONObject, fallbackStu: String): LostReport = LostReport(
        id = d.optString("id").ifBlank { docId.removePrefix("rep_") },
        kind = d.optString("kind", "lost"),
        studentId = d.optString("studentId").ifBlank { fallbackStu },
        name = d.optString("name"),
        roll = d.optString("roll"),
        phone = d.optString("phone"),
        email = d.optString("email"),
        cat = d.optString("cat"),
        desc = d.optString("desc"),
        zone = d.optString("zone", "Not specified"),
        x = d.optInt("x", 0).takeIf { it > 0 },
        y = d.optInt("y", 0).takeIf { it > 0 },
        whenStr = d.optString("when"),
        whenTs = d.optLong("whenTs", 0L),
        ts = d.optLong("ts", 0L),
        status = d.optString("status", "open"),
        resolvedAt = d.optLong("resolvedAt", 0L)
    )

    fun extractLostReports(docs: List<RawDoc>): List<LostReport> {
        val out = ArrayList<LostReport>()
        val seen = HashSet<String>()
        for (doc in docs) {
            val d = doc.data
            if ((d.optString("kind") == "lost" || (d.has("desc") && d.has("cat"))) && d.optString("studentId").isNotBlank()) {
                val r = parseLostReport(doc.id, d, doc.id)
                if (seen.add(r.id)) out.add(r)
                continue
            }
            val keys = d.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = d.optJSONObject(k)
                if (v != null && (v.optString("kind") == "lost" || (v.has("desc") && v.has("cat")))) {
                    val r = parseLostReport(k, v, doc.id)
                    if (seen.add(r.id)) out.add(r)
                }
            }
        }
        return out.sortedByDescending { it.ts }
    }

    fun parseClaim(id: String, d: JSONObject): ClaimItem = ClaimItem(
        id = id,
        itemId = d.optString("itemId"),
        itemDesc = d.optString("itemDesc"),
        cat = d.optString("cat"),
        studentId = d.optString("studentId"),
        status = d.optString("status", "requested"),
        ts = d.optLong("ts", 0L),
        handoverCode = if (d.isNull("handoverCode")) null else d.optString("handoverCode").takeIf { it.isNotBlank() },
        failedAttempts = d.optInt("failedAttempts", 0),
        lockedUntil = d.optLong("lockedUntil", 0L),
        codeCreatedAt = d.optLong("codeCreatedAt", 0L),
        rejectReason = d.optString("rejectReason")
    )

    fun parseAllAnswers(docs: List<RawDoc>): Map<String, Map<String, ClaimAnswer>> {
        val result = HashMap<String, Map<String, ClaimAnswer>>()
        for (doc in docs) {
            val perClaim = HashMap<String, ClaimAnswer>()
            val keys = doc.data.keys()
            while (keys.hasNext()) {
                val cid = keys.next()
                val o = doc.data.optJSONObject(cid)
                if (o != null) perClaim[cid] = ClaimAnswer(o.optString("a1"), o.optString("a2"))
            }
            result[doc.id] = perClaim
        }
        return result
    }

    fun parseHandover(id: String, d: JSONObject): HandoverRecord = HandoverRecord(
        id = id,
        claimId = d.optString("claimId"),
        itemId = d.optString("itemId"),
        itemDesc = d.optString("itemDesc"),
        roll = d.optString("roll"),
        studentName = d.optString("studentName"),
        by = d.optString("by"),
        idChecked = d.optBoolean("idChecked", true),
        codeVerified = d.optBoolean("codeVerified", true),
        at = d.optLong("at", 0L)
    )

    fun parseAllowlist(docs: List<RawDoc>): List<AdminAllowEntry> {
        val map = LinkedHashMap<String, AdminAllowEntry>()
        map[AppConstants.PRIMARY_MANAGER_EMAIL] = AdminAllowEntry(
            email = AppConstants.PRIMARY_MANAGER_EMAIL,
            username = "Tharan (Primary)",
            role = "manager",
            isPrimary = true
        )
        for (doc in docs) {
            val em = doc.data.optString("email").ifBlank { doc.id }.trim().lowercase(Locale.ROOT)
            if (em.isNotBlank()) {
                map[em] = AdminAllowEntry(
                    email = em,
                    username = doc.data.optString("username").ifBlank { em.substringBefore('@') },
                    role = doc.data.optString("role", "admin"),
                    at = doc.data.optLong("at", 0L),
                    isPrimary = (em == AppConstants.PRIMARY_MANAGER_EMAIL)
                )
            }
        }
        return map.values.toList()
    }

    fun parseReturnEntries(d: JSONObject?): List<ReturnEntry> {
        if (d == null) return emptyList()
        val list = ArrayList<ReturnEntry>()
        val keys = d.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k.startsWith("log_")) {
                val v = d.optJSONObject(k)
                if (v != null) list.add(ReturnEntry(v.optString("desc"), v.optLong("at", 0L)))
            }
        }
        return list.sortedByDescending { it.at }
    }

    fun parseBroadcasts(d: JSONObject?): List<BroadcastNotice> {
        if (d == null) return emptyList()
        val arr = d.optJSONArray("list") ?: return emptyList()
        val out = ArrayList<BroadcastNotice>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id")
            if (id.isNotBlank()) {
                out.add(
                    BroadcastNotice(
                        id = id,
                        title = o.optString("title"),
                        body = o.optString("body"),
                        by = o.optString("by"),
                        at = o.optLong("at", 0L)
                    )
                )
            }
        }
        return out.sortedByDescending { it.at }
    }
}

object NotifEvaluator {

    private fun buildStudentClaimStatusNotif(c: ClaimItem): PendingAppNotification = when (c.status) {
        "approved" -> PendingAppNotification(
            "Claim Approved!",
            "Staff approved your claim for \"${c.itemDesc}\".",
            isAlert = false,
            targetTab = "myclaims"
        )
        "ready" -> {
            val codePart = c.handoverCode?.takeIf { it.length == 6 }?.let { " (Code: ${it.substring(0, 3)} ${it.substring(3)})" } ?: ""
            PendingAppNotification(
                "Ready for Pickup!",
                "\"${c.itemDesc}\" is ready at the admin office$codePart. Bring your College ID.",
                isAlert = false,
                targetTab = "myclaims"
            )
        }
        "collected" -> PendingAppNotification(
            "Item Collected!",
            "Handover completed for \"${c.itemDesc}\". Glad you got it back!",
            isAlert = false,
            targetTab = "myclaims"
        )
        "in_person" -> PendingAppNotification(
            "In-Person Verification Needed",
            "Please visit the admin office with your College ID and physical proof for \"${c.itemDesc}\".",
            isAlert = true,
            targetTab = "myclaims"
        )
        "rejected" -> PendingAppNotification(
            "Claim Not Approved",
            c.rejectReason.ifBlank { "Verification answers for \"${c.itemDesc}\" did not match." },
            isAlert = true,
            targetTab = "myclaims"
        )
        else -> PendingAppNotification(
            "Claim Status Updated",
            "\"${c.itemDesc}\" status changed to ${c.status}.",
            isAlert = true,
            targetTab = "myclaims"
        )
    }

    fun evaluateStudent(
        store: NotifTrackerStore,
        uid: String,
        items: List<FoundItem>,
        myLost: List<LostReport>,
        claims: List<ClaimItem>,
        broadcasts: List<BroadcastNotice> = emptyList()
    ): List<PendingAppNotification> {
        val out = ArrayList<PendingAppNotification>()

        // 1. Admin posted a new public found item
        val unclaimed = items.filter { it.status == "unclaimed" }
        val unclaimedIds = unclaimed.map { it.id }
        if (!store.isInitialized(uid, "student_items")) {
            store.seedSet(uid, "student_items", unclaimedIds)
        } else {
            val newIds = store.filterNewAndRecord(uid, "student_items", unclaimedIds).toSet()
            val added = unclaimed.filter { it.id in newIds }
            if (added.isNotEmpty()) {
                val latest = added.last()
                val msg = if (added.size == 1) {
                    "${latest.cat}: \"${latest.desc}\" found at ${latest.loc}"
                } else {
                    "${added.size} new found items logged by staff (latest: ${latest.desc})"
                }
                out.add(PendingAppNotification("New Found Item Posted!", msg, isAlert = true, targetTab = "browse"))
            }
        }

        // 2. Match occurred for student's open lost reports
        val openLost = myLost.filter { it.status != "resolved" }
        val matches = CampusMatcher.findMatches(openLost, unclaimed)
        val pairKeys = matches.flatMap { g -> g.candidates.map { "${g.lost.id}_${it.item.id}" } }
        if (!store.isInitialized(uid, "student_matches")) {
            store.seedSet(uid, "student_matches", pairKeys)
        } else {
            val freshKeys = store.filterNewAndRecord(uid, "student_matches", pairKeys).toSet()
            var newMatchTxt = ""
            for (g in matches) {
                for (c in g.candidates) {
                    if ("${g.lost.id}_${c.item.id}" in freshKeys) {
                        newMatchTxt = "${c.percent}% match found for your lost ${g.lost.desc}: \"${c.item.desc}\""
                    }
                }
            }
            if (newMatchTxt.isNotBlank()) {
                out.add(PendingAppNotification("Match Found for Your Lost Item!", newMatchTxt, isAlert = false, targetTab = "matches"))
            }
        }

        // 3. Claim status updates & lockout alerts
        out.addAll(evaluateClaims(store, uid, claims, isStaff = false, profiles = emptyList()))
        val nowMs = System.currentTimeMillis()
        claims.filter { it.studentId == uid }.forEach { c ->
            if (c.lockedUntil > nowMs && store.recordSingleIfNew(uid, "claim_lockouts", "${c.id}_${c.lockedUntil}")) {
                val mins = maxOf(1L, (c.lockedUntil - nowMs + 59_999L) / 60_000L)
                out.add(
                    PendingAppNotification(
                        "Security Alert: Handover Locked",
                        "3 incorrect handover codes were entered for \"${c.itemDesc}\". Locked for $mins minute(s).",
                        isAlert = true,
                        targetTab = "myclaims"
                    )
                )
            }
        }
        // 4. Admin broadcast announcements / instructions
        val bIds = broadcasts.map { it.id }
        if (!store.isInitialized(uid, "student_broadcasts")) {
            store.seedSet(uid, "student_broadcasts", bIds)
        } else {
            val newBIds = store.filterNewAndRecord(uid, "student_broadcasts", bIds).toSet()
            broadcasts.filter { it.id in newBIds }.forEach { b ->
                out.add(
                    PendingAppNotification(
                        b.title.ifBlank { "Campus Notice" },
                        b.body,
                        isAlert = true,
                        targetTab = "browse"
                    )
                )
            }
        }
        return out
    }

    fun evaluateAdmin(
        store: NotifTrackerStore,
        uid: String,
        lostList: List<LostReport>,
        privItems: List<FoundItem>,
        claims: List<ClaimItem>,
        profiles: List<UserProfile>
    ): List<PendingAppNotification> {
        val out = ArrayList<PendingAppNotification>()

        // 1. Student reported a lost item
        val openLost = lostList.filter { it.status != "resolved" }
        val openLostIds = openLost.map { it.id }
        if (!store.isInitialized(uid, "admin_lost")) {
            store.seedSet(uid, "admin_lost", openLostIds)
        } else {
            val freshIds = store.filterNewAndRecord(uid, "admin_lost", openLostIds).toSet()
            openLost.filter { it.id in freshIds }.forEach { l ->
                out.add(
                    PendingAppNotification(
                        "New Lost Item Reported!",
                        "${l.name.ifBlank { "Student" }} reported lost: ${l.desc} at ${l.zone}",
                        isAlert = true,
                        targetTab = "dash"
                    )
                )
            }
        }

        // 2. Match occurred (admin)
        val unclaimed = privItems.filter { it.status == "unclaimed" }
        val matches = CampusMatcher.findMatches(openLost, unclaimed)
        val pairKeys = matches.flatMap { g -> g.candidates.map { "${g.lost.id}_${it.item.id}" } }
        if (!store.isInitialized(uid, "admin_matches")) {
            store.seedSet(uid, "admin_matches", pairKeys)
        } else {
            val freshKeys = store.filterNewAndRecord(uid, "admin_matches", pairKeys).toSet()
            val fresh = ArrayList<Pair<LostReport, MatchCandidate>>()
            for (g in matches) {
                for (c in g.candidates) {
                    if ("${g.lost.id}_${c.item.id}" in freshKeys) fresh.add(Pair(g.lost, c))
                }
            }
            if (fresh.isNotEmpty()) {
                val (l, mc) = fresh.first()
                val msg = if (fresh.size == 1) {
                    "${mc.percent}% match: \"${l.desc}\" (${l.name.ifBlank { "Student" }}) ↔ \"${mc.item.desc}\""
                } else {
                    "${fresh.size} new high-accuracy matches detected (e.g. ${mc.percent}% match for \"${l.desc}\")"
                }
                out.add(PendingAppNotification("New Match Detected!", msg, isAlert = false, targetTab = "matches"))
            }
        }

        // 3. New student claim submissions only
        out.addAll(evaluateClaims(store, uid, claims, isStaff = true, profiles = profiles))
        return out
    }

    private fun evaluateClaims(
        store: NotifTrackerStore,
        uid: String,
        claims: List<ClaimItem>,
        isStaff: Boolean,
        profiles: List<UserProfile>
    ): List<PendingAppNotification> {
        val out = ArrayList<PendingAppNotification>()
        val scope = if (isStaff) "staff_claims" else "student_claims"
        val list = if (isStaff) claims else claims.filter { it.studentId == uid }
        val map = store.getStatusMap(uid, scope)
        if (!store.isInitialized(uid, scope)) {
            list.forEach { map[it.id] = it.status }
            store.saveStatusMap(uid, scope, map, markInit = true)
            return out
        }
        var dirty = false
        for (c in list) {
            val prev = map[c.id]
            val claimantName = profiles.firstOrNull { it.uid == c.studentId }?.name?.ifBlank { "Student" } ?: "Student"
            if (prev == null) {
                map[c.id] = c.status
                dirty = true
                if (isStaff) {
                    if (c.status == "requested") {
                        out.add(
                            PendingAppNotification(
                                "New Claim Submitted!",
                                "$claimantName claimed \"${c.itemDesc}\"",
                                isAlert = true,
                                targetTab = "claims"
                            )
                        )
                    }
                } else {
                    if (c.status == "requested") {
                        out.add(
                            PendingAppNotification(
                                "Claim Submitted!",
                                "Your claim for \"${c.itemDesc}\" was sent for staff review.",
                                isAlert = false,
                                targetTab = "myclaims"
                            )
                        )
                    } else {
                        out.add(buildStudentClaimStatusNotif(c))
                    }
                }
            } else if (prev != c.status) {
                map[c.id] = c.status
                dirty = true
                if (!isStaff) {
                    out.add(buildStudentClaimStatusNotif(c))
                }
            }
        }
        if (dirty) {
            store.saveStatusMap(uid, scope, map, markInit = true)
        }
        return out
    }

    /**
     * Shared headless sync used by both WorkManager periodic fallback and the
     * instant Supabase Realtime Foreground Service when the UI is closed/backgrounded.
     */
    suspend fun syncBackgroundAndNotify(context: Context) {
        val api = SupabaseApi(context)
        val notifications = NotificationHelper(context)
        notifications.createChannel()

        if (!notifications.isEnabled()) return
        val session = api.session ?: return
        if (!api.isProfileReady()) return

        api.ensureValidToken()
        val store = NotifTrackerStore(context)
        val role = api.getSavedRole()

        val itemsDocs = api.getCollection("items")
        val pubItems = itemsDocs.map { SupabaseParsers.parseFoundItem(it.id, it.data) }
        val broadcastsDoc = try { api.getDoc("settings", "broadcasts") } catch (_: Exception) { null }
        val broadcasts = SupabaseParsers.parseBroadcasts(broadcastsDoc?.data)

        val alerts = if (role == UserRole.STUDENT) {
            val claimsDocs = api.getCollection("claims", "studentId", session.uid)
            val claims = claimsDocs.map { SupabaseParsers.parseClaim(it.id, it.data) }
            val userDocs = api.getCollection("data/users/${session.uid}")
            val myLost = userDocs.filter { it.id != "profile" && it.data.optString("kind") == "lost" }
                .map { SupabaseParsers.parseLostReport(it.id, it.data, session.uid) }
            evaluateStudent(store, session.uid, pubItems, myLost, claims, broadcasts)
        } else {
            val claims = api.getCollection("claims").map { SupabaseParsers.parseClaim(it.id, it.data) }
            val privItems = api.getCollection("itemPrivate").map { SupabaseParsers.parseFoundItem(it.id, it.data) }
            val lostReports = SupabaseParsers.extractLostReports(api.getCollection("lost"))
            val profiles = api.getCollection("profiles").map { SupabaseParsers.parseProfile(it.id, it.data, it.id) }
            evaluateAdmin(store, session.uid, lostReports, privItems, claims, profiles)
        }

        alerts.forEach { n ->
            store.appendHistory(session.uid, n.title, n.body, n.isAlert, n.targetTab)
            notifications.showSystemNotification(n.title, n.body, n.targetTab)
        }
    }
}

class SupabaseSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            NotifEvaluator.syncBackgroundAndNotify(applicationContext)
            Result.success()
        } catch (_: IllegalStateException) {
            // Session invalid / expired refresh token; do not keep failing
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "lf_supabase_periodic_sync"
        private const val QUICK_WORK_NAME = "lf_supabase_quick_sync"

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<SupabaseSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        }

        fun scheduleQuickCatchup(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<SupabaseSyncWorker>()
                .setConstraints(constraints)
                .setInitialDelay(2, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                QUICK_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                req
            )
        }

        fun cancelAll(context: Context) {
            val wm = WorkManager.getInstance(context.applicationContext)
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            wm.cancelUniqueWork(QUICK_WORK_NAME)
        }
    }
}
