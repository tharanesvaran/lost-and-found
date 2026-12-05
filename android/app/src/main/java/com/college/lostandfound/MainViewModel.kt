package com.college.lostandfound

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale
import kotlin.random.Random

data class AppUiState(
    val isLoading: Boolean = true,
    val isSyncing: Boolean = false,
    val isLoggedIn: Boolean = false,
    val needsOnboarding: Boolean = false,
    val authUser: AuthUser? = null,
    val role: UserRole = UserRole.STUDENT,
    val adminName: String = "",
    val profile: UserProfile? = null,
    val currentTab: String = "browse",
    val browseFilter: String = "all",
    val browseQuery: String = "",
    val dashFilter: String = "all",
    val dashQuery: String = "",
    val studentsQuery: String = "",
    val holdDays: Int = 45,
    val notifsEnabled: Boolean = true,
    val isDarkTheme: Boolean = false,
    val publicItems: List<FoundItem> = emptyList(),
    val privItems: List<FoundItem> = emptyList(),
    val lostReports: List<LostReport> = emptyList(),
    val myLostReports: List<LostReport> = emptyList(),
    val claims: List<ClaimItem> = emptyList(),
    val claimAnswers: Map<String, Map<String, ClaimAnswer>> = emptyMap(),
    val profiles: List<UserProfile> = emptyList(),
    val handovers: List<HandoverRecord> = emptyList(),
    val allowlist: List<AdminAllowEntry> = emptyList(),
    val myReturns: List<ReturnEntry> = emptyList(),
    val toastMessage: String? = null,
    val activeBanner: InAppBannerData? = null
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    val api = SupabaseApi(app)
    val notifications = NotificationHelper(app)

    private val _ui = MutableStateFlow(
        AppUiState(
            notifsEnabled = notifications.isEnabled(),
            isDarkTheme = notifications.isDarkTheme()
        )
    )
    val ui: StateFlow<AppUiState> = _ui.asStateFlow()

    private var syncJob: Job? = null

    // Notification deduplication trackers
    private var studentItemsInit = false
    private val seenStudentItemIds = HashSet<String>()
    private var studentMatchesInit = false
    private val seenStudentMatchPairs = HashSet<String>()
    private var adminLostInit = false
    private val seenAdminLostIds = HashSet<String>()
    private var adminMatchesInit = false
    private val seenAdminMatchPairs = HashSet<String>()
    private var claimStatusInit = false
    private val seenClaimStatuses = HashMap<String, String>()
    private val seenClaimLockouts = HashSet<String>()

    init {
        notifications.createChannel()
        restoreSession()
    }

    fun clearToast() {
        _ui.update { it.copy(toastMessage = null) }
    }

    fun dismissBanner() {
        _ui.update { it.copy(activeBanner = null) }
    }

    private fun showToast(msg: String) {
        _ui.update { it.copy(toastMessage = msg) }
    }

    fun switchTab(tab: String) {
        _ui.update { it.copy(currentTab = tab) }
    }

    fun toggleTheme() {
        val next = !_ui.value.isDarkTheme
        notifications.setDarkTheme(next)
        _ui.update { it.copy(isDarkTheme = next) }
    }

    fun setBrowseFilter(cat: String) = _ui.update { it.copy(browseFilter = cat) }
    fun setBrowseQuery(q: String) = _ui.update { it.copy(browseQuery = q) }
    fun setDashFilter(f: String) = _ui.update { it.copy(dashFilter = f) }
    fun setDashQuery(q: String) = _ui.update { it.copy(dashQuery = q) }
    fun setStudentsQuery(q: String) = _ui.update { it.copy(studentsQuery = q) }

    fun restoreSession() {
        viewModelScope.launch {
            val saved = api.session
            if (saved == null) {
                _ui.update { it.copy(isLoading = false, isLoggedIn = false) }
                return@launch
            }
            try {
                api.ensureValidToken()
                routeAuthenticatedUser(api.session!!)
            } catch (e: Exception) {
                api.clearSession()
                _ui.update { it.copy(isLoading = false, isLoggedIn = false, authUser = null) }
            }
        }
    }

    fun handleOAuthRedirect(uri: Uri) {
        viewModelScope.launch {
            _ui.update { it.copy(isLoading = true) }
            try {
                val user = api.handleAuthCallbackUri(uri)
                if (user != null) {
                    routeAuthenticatedUser(user)
                } else {
                    _ui.update { it.copy(isLoading = false) }
                }
            } catch (e: Exception) {
                _ui.update { it.copy(isLoading = false, isLoggedIn = false) }
                showToast("Sign-in failed: ${e.message ?: "OAuth error"}")
            }
        }
    }

    private suspend fun routeAuthenticatedUser(user: AuthUser) {
        val email = user.email.trim().lowercase(Locale.ROOT)
        val isSuperMgr = AppConstants.isPrimaryManager(email)
        var canEdit = isSuperMgr
        var isMgr = isSuperMgr
        var admName = if (isSuperMgr) "Tharan" else user.name

        try {
            val allowDoc = api.getDoc("adminAllowlist", email)
            if (allowDoc != null) {
                canEdit = true
                val r = allowDoc.data.optString("role", "admin")
                if (r == "manager") isMgr = true
                admName = allowDoc.data.optString("username")
                    .ifBlank { allowDoc.data.optString("name") }
                    .ifBlank { user.name }
            }
        } catch (_: Exception) {
        }

        val role = when {
            isMgr -> UserRole.MANAGER
            canEdit -> UserRole.ADMIN
            else -> UserRole.STUDENT
        }

        val existingProfile = try {
            api.getDoc("data/users/${user.uid}", "profile")?.let { parseProfile(it.id, it.data, user.uid) }
        } catch (_: Exception) {
            null
        }

        if (role == UserRole.STUDENT && existingProfile == null) {
            _ui.update {
                it.copy(
                    isLoading = false,
                    isLoggedIn = true,
                    needsOnboarding = true,
                    authUser = user,
                    role = role,
                    profile = null
                )
            }
            return
        }

        val effectiveProfile = existingProfile ?: UserProfile(
            uid = user.uid,
            name = user.name.ifBlank { admName },
            roll = if (isMgr) "Manager" else "Staff Admin",
            dept = if (isMgr) "Administration (Manager)" else "Campus Administration",
            email = user.email,
            role = if (isMgr) "manager" else "admin",
            notifsEnabled = notifications.isEnabled()
        )

        if (role != UserRole.STUDENT) {
            try {
                val admObj = JSONObject()
                    .put("username", admName)
                    .put("name", user.name)
                    .put("email", user.email)
                    .put("role", if (isMgr) "manager" else "admin")
                    .put("at", System.currentTimeMillis())
                api.setDoc("adminUsers", user.uid, admObj)
            } catch (_: Exception) {
            }
        }

        resetNotifTrackers()
        val defaultTab = if (role == UserRole.STUDENT) "browse" else "dash"
        _ui.update {
            it.copy(
                isLoading = false,
                isLoggedIn = true,
                needsOnboarding = false,
                authUser = user,
                role = role,
                adminName = admName,
                profile = effectiveProfile,
                currentTab = defaultTab,
                notifsEnabled = notifications.isEnabled()
            )
        }
        startSyncLoop()
    }

    fun completeOnboarding(name: String, roll: String, phone: String, year: String, dept: String) {
        val user = _ui.value.authUser ?: return
        viewModelScope.launch {
            try {
                val cleanRoll = roll.trim().uppercase(Locale.ROOT)
                val email = user.email.trim().lowercase(Locale.ROOT)
                val pJson = JSONObject()
                    .put("uid", user.uid)
                    .put("name", name.trim())
                    .put("roll", cleanRoll)
                    .put("phone", phone.trim())
                    .put("email", email)
                    .put("year", year)
                    .put("dept", dept.trim())
                    .put("notifsEnabled", notifications.isEnabled())
                    .put("at", System.currentTimeMillis())

                api.setDoc("data/users/${user.uid}", "profile", pJson)
                api.setDoc("profiles", user.uid, pJson)

                val prof = parseProfile("profile", pJson, user.uid)
                resetNotifTrackers()
                _ui.update {
                    it.copy(
                        needsOnboarding = false,
                        profile = prof,
                        currentTab = "browse"
                    )
                }
                showToast("Welcome! Profile saved.")
                startSyncLoop()
            } catch (e: Exception) {
                showToast("Could not save profile: ${e.message ?: "error"}")
            }
        }
    }

    fun signOut() {
        syncJob?.cancel()
        syncJob = null
        resetNotifTrackers()
        viewModelScope.launch {
            api.signOutRemote()
            _ui.value = AppUiState(
                isLoading = false,
                isLoggedIn = false,
                notifsEnabled = notifications.isEnabled(),
                isDarkTheme = notifications.isDarkTheme(),
                toastMessage = "Signed out successfully"
            )
        }
    }

    private fun resetNotifTrackers() {
        studentItemsInit = false
        seenStudentItemIds.clear()
        studentMatchesInit = false
        seenStudentMatchPairs.clear()
        adminLostInit = false
        seenAdminLostIds.clear()
        adminMatchesInit = false
        seenAdminMatchPairs.clear()
        claimStatusInit = false
        seenClaimStatuses.clear()
        seenClaimLockouts.clear()
    }

    private fun startSyncLoop() {
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            while (isActive) {
                refreshNow(silent = true)
                delay(5_000L)
            }
        }
    }

    fun refreshNow(silent: Boolean = false) {
        val state = _ui.value
        val user = state.authUser ?: return
        if (!state.isLoggedIn || state.needsOnboarding) return

        viewModelScope.launch {
            if (!silent) _ui.update { it.copy(isSyncing = true) }
            try {
                val settingsDoc = api.getDoc("settings", "main")
                val holdDays = settingsDoc?.data?.optInt("holdDays", 45) ?: 45

                val itemsDocs = api.getCollection("items")
                val pubItems = itemsDocs.map { parseFoundItem(it.id, it.data) }.sortedByDescending { it.foundAt }

                val claimsDocs = if (state.role == UserRole.STUDENT) {
                    api.getCollection("claims", "studentId", user.uid)
                } else {
                    api.getCollection("claims")
                }
                val claimsList = claimsDocs.map { parseClaim(it.id, it.data) }.sortedByDescending { it.ts }

                val myReturnDoc = try { api.getDoc("returns", user.uid) } catch (_: Exception) { null }
                val returnsList = parseReturnEntries(myReturnDoc?.data)

                if (state.role == UserRole.STUDENT) {
                    val userDocs = api.getCollection("data/users/${user.uid}")
                    val profDoc = userDocs.firstOrNull { it.id == "profile" }
                    val updatedProfile = profDoc?.let { parseProfile(it.id, it.data, user.uid) } ?: state.profile
                    val myLost = userDocs.filter { it.id != "profile" && it.data.optString("kind") == "lost" }
                        .map { parseLostReport(it.id, it.data, user.uid) }
                        .sortedByDescending { it.ts }

                    _ui.update {
                        it.copy(
                            isSyncing = false,
                            holdDays = holdDays,
                            profile = updatedProfile,
                            publicItems = pubItems,
                            myLostReports = myLost,
                            claims = claimsList,
                            myReturns = returnsList
                        )
                    }
                    evaluateStudentNotifications(pubItems, myLost, claimsList, user.uid)
                } else {
                    val privDocs = api.getCollection("itemPrivate")
                    val privItems = privDocs.map { parseFoundItem(it.id, it.data) }.sortedByDescending { it.foundAt }
                    val ansDocs = api.getCollection("claimAnswers")
                    val answersMap = parseAllAnswers(ansDocs)
                    val lostDocs = api.getCollection("lost")
                    val allLost = extractLostReports(lostDocs)
                    val profDocs = api.getCollection("profiles")
                    val profilesList = profDocs.map { parseProfile(it.id, it.data, it.id) }
                    val handoverDocs = api.getCollection("handovers")
                    val handoversList = handoverDocs.map { parseHandover(it.id, it.data) }.sortedByDescending { it.at }
                    val allowDocs = api.getCollection("adminAllowlist")
                    val allowList = parseAllowlist(allowDocs)

                    _ui.update {
                        it.copy(
                            isSyncing = false,
                            holdDays = holdDays,
                            publicItems = pubItems,
                            privItems = privItems,
                            claims = claimsList,
                            claimAnswers = answersMap,
                            lostReports = allLost,
                            profiles = profilesList,
                            handovers = handoversList,
                            allowlist = allowList,
                            myReturns = returnsList
                        )
                    }
                    sweepExpiredItems(privItems)
                    evaluateAdminNotifications(allLost, privItems, claimsList, profilesList)
                }
            } catch (e: Exception) {
                _ui.update { it.copy(isSyncing = false) }
                if (!silent) showToast("Sync error: ${e.message ?: "Check network"}")
            }
        }
    }

    private suspend fun sweepExpiredItems(items: List<FoundItem>) {
        val nowMs = System.currentTimeMillis()
        val due = items.filter { it.status == "unclaimed" && it.expiresAt > 0 && it.expiresAt < nowMs }
        if (due.isEmpty()) return
        for (item in due) {
            try {
                val patch = JSONObject().put("status", "expired")
                api.updateDoc("itemPrivate", item.id, patch)
                if (!item.sensitive) {
                    api.updateDoc("items", item.id, patch)
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun triggerAppNotification(title: String, body: String, isAlert: Boolean, targetTab: String?) {
        if (!_ui.value.notifsEnabled) return
        _ui.update {
            it.copy(
                activeBanner = InAppBannerData(
                    title = title,
                    body = body,
                    isAlert = isAlert,
                    targetTab = targetTab
                )
            )
        }
        notifications.showSystemNotification(title, body, targetTab)
    }

    fun sendClaimTypingNotification(itemDesc: String) {
        triggerAppNotification(
            title = "You are now claiming your item",
            body = "Answering verification questions for \"$itemDesc\". Submit your answers to send the claim.",
            isAlert = false,
            targetTab = null
        )
    }

    fun sendTestNotification() {
        if (!_ui.value.notifsEnabled) {
            showToast("Notifications are turned OFF. Enable alerts first.")
            return
        }
        triggerAppNotification(
            title = "Test Notification",
            body = "Native notifications and alerts are active on your Android device!",
            isAlert = false,
            targetTab = null
        )
        showToast("Test alert sent!")
    }

    private fun evaluateStudentNotifications(
        items: List<FoundItem>,
        myLost: List<LostReport>,
        claims: List<ClaimItem>,
        uid: String
    ) {
        // 1. Admin posted a new public found item
        val unclaimed = items.filter { it.status == "unclaimed" }
        if (!studentItemsInit) {
            unclaimed.forEach { seenStudentItemIds.add(it.id) }
            studentItemsInit = true
        } else {
            val added = unclaimed.filter { seenStudentItemIds.add(it.id) }
            if (added.isNotEmpty()) {
                val latest = added.last()
                val msg = if (added.size == 1) {
                    "${latest.cat}: \"${latest.desc}\" found at ${latest.loc}"
                } else {
                    "${added.size} new found items logged by staff (latest: ${latest.desc})"
                }
                triggerAppNotification("New Found Item Posted!", msg, isAlert = true, targetTab = "browse")
            }
        }

        // 2. Match occurred for student's open lost reports
        val openLost = myLost.filter { it.status != "resolved" }
        val matches = CampusMatcher.findMatches(openLost, unclaimed)
        if (!studentMatchesInit) {
            matches.forEach { g -> g.candidates.forEach { c -> seenStudentMatchPairs.add("${g.lost.id}_${c.item.id}") } }
            studentMatchesInit = true
        } else {
            var newMatchTxt = ""
            matches.forEach { g ->
                g.candidates.forEach { c ->
                    if (seenStudentMatchPairs.add("${g.lost.id}_${c.item.id}")) {
                        newMatchTxt = "${c.percent}% match found for your lost ${g.lost.desc}: \"${c.item.desc}\""
                    }
                }
            }
            if (newMatchTxt.isNotBlank()) {
                triggerAppNotification("Match Found for Your Lost Item!", newMatchTxt, isAlert = false, targetTab = "matches")
            }
        }

        // 3. Every claim status transition & lockout alert
        evaluateClaimStatusNotifications(claims, isStaff = false, profiles = emptyList(), myUid = uid)
        val nowMs = System.currentTimeMillis()
        claims.filter { it.studentId == uid }.forEach { c ->
            if (c.lockedUntil > nowMs && seenClaimLockouts.add("${c.id}_${c.lockedUntil}")) {
                val mins = maxOf(1L, (c.lockedUntil - nowMs + 59_999L) / 60_000L)
                triggerAppNotification(
                    "Security Alert: Handover Locked",
                    "3 incorrect handover codes were entered for \"${c.itemDesc}\". Locked for $mins minute(s).",
                    isAlert = true,
                    targetTab = "myclaims"
                )
            }
        }
    }

    private fun evaluateAdminNotifications(
        lostList: List<LostReport>,
        privItems: List<FoundItem>,
        claims: List<ClaimItem>,
        profiles: List<UserProfile>
    ) {
        // 1. Student reported a lost item
        val openLost = lostList.filter { it.status != "resolved" }
        if (!adminLostInit) {
            openLost.forEach { seenAdminLostIds.add(it.id) }
            adminLostInit = true
        } else {
            openLost.forEach { l ->
                if (seenAdminLostIds.add(l.id)) {
                    triggerAppNotification(
                        "New Lost Item Reported!",
                        "${l.name.ifBlank { "Student" }} reported lost: ${l.desc} at ${l.zone}",
                        isAlert = true,
                        targetTab = "dash"
                    )
                }
            }
        }

        // 2. Match occurred (admin notification)
        val unclaimed = privItems.filter { it.status == "unclaimed" }
        val matches = CampusMatcher.findMatches(openLost, unclaimed)
        if (!adminMatchesInit) {
            matches.forEach { g -> g.candidates.forEach { c -> seenAdminMatchPairs.add("${g.lost.id}_${c.item.id}") } }
            adminMatchesInit = true
        } else {
            val fresh = ArrayList<Pair<LostReport, MatchCandidate>>()
            matches.forEach { g ->
                g.candidates.forEach { c ->
                    if (seenAdminMatchPairs.add("${g.lost.id}_${c.item.id}")) {
                        fresh.add(Pair(g.lost, c))
                    }
                }
            }
            if (fresh.isNotEmpty()) {
                val (l, mc) = fresh.first()
                val msg = if (fresh.size == 1) {
                    "${mc.percent}% match: \"${l.desc}\" (${l.name.ifBlank { "Student" }}) ↔ \"${mc.item.desc}\""
                } else {
                    "${fresh.size} new high-accuracy matches detected (e.g. ${mc.percent}% match for \"${l.desc}\")"
                }
                triggerAppNotification("New Match Detected!", msg, isAlert = false, targetTab = "matches")
            }
        }

        // 3. Claim submissions & status changes
        evaluateClaimStatusNotifications(claims, isStaff = true, profiles = profiles, myUid = "")
    }

    private fun notifyStudentClaimStatus(c: ClaimItem) {
        when (c.status) {
            "approved" -> triggerAppNotification("Claim Approved!", "Staff approved your claim for \"${c.itemDesc}\".", isAlert = false, targetTab = "myclaims")
            "ready" -> {
                val codePart = c.handoverCode?.takeIf { it.length == 6 }?.let { " (Code: ${it.substring(0, 3)} ${it.substring(3)})" } ?: ""
                triggerAppNotification("Ready for Pickup!", "\"${c.itemDesc}\" is ready at the admin office$codePart. Bring your College ID.", isAlert = false, targetTab = "myclaims")
            }
            "collected" -> triggerAppNotification("Item Collected!", "Handover completed for \"${c.itemDesc}\". Glad you got it back!", isAlert = false, targetTab = "myclaims")
            "rejected" -> triggerAppNotification("Claim Not Approved", "Verification answers for \"${c.itemDesc}\" did not match.", isAlert = true, targetTab = "myclaims")
            else -> triggerAppNotification("Claim Status Updated", "\"${c.itemDesc}\" status changed to ${c.status}.", isAlert = true, targetTab = "myclaims")
        }
    }

    private fun evaluateClaimStatusNotifications(
        claims: List<ClaimItem>,
        isStaff: Boolean,
        profiles: List<UserProfile>,
        myUid: String
    ) {
        val list = if (isStaff) claims else claims.filter { it.studentId == myUid }
        if (!claimStatusInit) {
            list.forEach { seenClaimStatuses[it.id] = it.status }
            claimStatusInit = true
            return
        }
        for (c in list) {
            val prev = seenClaimStatuses[c.id]
            val claimantName = profiles.firstOrNull { it.uid == c.studentId }?.name?.ifBlank { "Student" } ?: "Student"
            if (prev == null) {
                seenClaimStatuses[c.id] = c.status
                if (isStaff) {
                    if (c.status == "requested") {
                        triggerAppNotification("New Claim Submitted!", "$claimantName claimed \"${c.itemDesc}\"", isAlert = true, targetTab = "claims")
                    }
                } else {
                    if (c.status == "requested") {
                        triggerAppNotification("Claim Submitted!", "Your claim for \"${c.itemDesc}\" was sent for staff review.", isAlert = false, targetTab = "myclaims")
                    } else {
                        notifyStudentClaimStatus(c)
                    }
                }
            } else if (prev != c.status) {
                seenClaimStatuses[c.id] = c.status
                if (!isStaff) {
                    notifyStudentClaimStatus(c)
                }
            }
        }
    }

    // ==================== STUDENT ACTIONS ====================

    fun toggleNotifsEnabled(enabled: Boolean) {
        notifications.setEnabled(enabled)
        _ui.update {
            it.copy(
                notifsEnabled = enabled,
                profile = it.profile?.copy(notifsEnabled = enabled)
            )
        }
        val uid = _ui.value.authUser?.uid ?: return
        viewModelScope.launch {
            try {
                val patch = JSONObject().put("notifsEnabled", enabled)
                api.updateDoc("profiles", uid, patch)
                api.updateDoc("data/users/$uid", "profile", patch)
            } catch (_: Exception) {
            }
        }
        showToast(if (enabled) "Notifications turned ON" else "Notifications turned OFF")
    }

    fun submitClaim(item: FoundItem, ans1: String, ans2: String) {
        val uid = _ui.value.authUser?.uid ?: return
        val dup = _ui.value.claims.any { it.itemId == item.id && it.studentId == uid && it.status != "rejected" }
        if (dup) {
            showToast("You already claimed this item.")
            return
        }
        viewModelScope.launch {
            try {
                val cid = api.newId()
                val claimJson = JSONObject()
                    .put("itemId", item.id)
                    .put("itemDesc", item.desc)
                    .put("cat", item.cat)
                    .put("studentId", uid)
                    .put("status", "requested")
                    .put("ts", System.currentTimeMillis())
                api.setDoc("claims", cid, claimJson)

                val ansJson = JSONObject().put("a1", ans1.trim()).put("a2", ans2.trim())
                api.putMapEntry("claimAnswers", uid, cid, ansJson)

                showToast("Claim sent. Track it under My claims.")
                refreshNow(silent = true)
            } catch (e: Exception) {
                showToast("Could not send claim: ${e.message ?: "error"}")
            }
        }
    }

    fun submitLostReport(cat: String, whenStr: String, desc: String, pick: MapPick?) {
        val state = _ui.value
        val uid = state.authUser?.uid ?: return
        val prof = state.profile ?: return
        viewModelScope.launch {
            try {
                val id = api.newId()
                val whenTs = AppConstants.parseDateMillis(whenStr, System.currentTimeMillis())
                val rec = JSONObject()
                    .put("id", id)
                    .put("kind", "lost")
                    .put("studentId", uid)
                    .put("name", prof.name.ifBlank { state.authUser.name })
                    .put("roll", prof.roll)
                    .put("phone", prof.phone)
                    .put("email", prof.email.ifBlank { state.authUser.email })
                    .put("cat", cat)
                    .put("desc", desc.trim())
                    .put("zone", pick?.zone ?: "Not specified")
                    .put("when", whenStr)
                    .put("whenTs", whenTs)
                    .put("ts", System.currentTimeMillis())
                    .put("status", "open")
                if (pick != null) {
                    rec.put("x", pick.x).put("y", pick.y)
                }

                api.putMapEntry("lost", uid, id, rec)
                api.setDoc("data/users/$uid", "rep_$id", rec)
                showToast("Lost report filed. We will flag matches.")
                _ui.update { it.copy(currentTab = "profile") }
                refreshNow(silent = true)
            } catch (e: Exception) {
                showToast("Could not submit report: ${e.message ?: "error"}")
            }
        }
    }

    /**
     * Strictly allows ONLY the posting student to mark their own lost report as resolved.
     * Admins, Managers, and other students are blocked cleanly.
     */
    fun resolveMyLostReport(reportId: String) {
        val state = _ui.value
        val uid = state.authUser?.uid
        if (state.role != UserRole.STUDENT || uid == null) {
            showToast("Access denied: Only the student who posted this lost report can mark it as resolved.")
            return
        }
        val rep = state.myLostReports.firstOrNull { it.id == reportId }
        if (rep == null || (rep.studentId.isNotBlank() && rep.studentId != uid)) {
            showToast("Access denied: You can only mark your own lost reports as resolved.")
            return
        }
        if (rep.status == "resolved") {
            showToast("This lost report is already marked as resolved.")
            return
        }
        viewModelScope.launch {
            try {
                val nowMs = System.currentTimeMillis()
                val existingDoc = api.getDoc("lost", uid)?.data
                if (existingDoc != null && existingDoc.has(reportId)) {
                    val cur = existingDoc.getJSONObject(reportId)
                    cur.put("status", "resolved").put("resolvedAt", nowMs)
                    existingDoc.put(reportId, cur)
                    api.setDoc("lost", uid, existingDoc)
                }
                val patch = JSONObject().put("status", "resolved").put("resolvedAt", nowMs)
                api.updateDoc("data/users/$uid", "rep_$reportId", patch)
                showToast("Lost report marked as resolved")
                refreshNow(silent = true)
            } catch (e: Exception) {
                showToast("Could not resolve report: ${e.message ?: "error"}")
            }
        }
    }

    // ==================== PROFILE & PHOTO ACTIONS ====================

    fun saveEditedProfile(
        target: UserProfile,
        isSelf: Boolean,
        name: String,
        roll: String,
        dept: String,
        phone: String,
        email: String,
        year: String,
        photoDataUri: String
    ) {
        val state = _ui.value
        val isManager = state.role == UserRole.MANAGER
        val isStaff = state.role != UserRole.STUDENT
        if (!isSelf && !isStaff) return
        if (!isSelf && !isManager && isManagerTarget(target)) {
            showToast("Access denied: Admins can only edit student details, not manager.")
            return
        }

        val canEditName = if (isSelf) isStaff else isStaff
        val canEditRoll = if (isSelf) isManager else isStaff
        val canEditDept = isStaff
        val canEditEmail = isManager
        val canEditPhoto = isManager
        val canEditYear = !(isSelf && isStaff)

        val uid = target.uid.ifBlank { state.authUser?.uid ?: return }
        val updated = JSONObject()
            .put("uid", uid)
            .put("name", if (canEditName) name.trim().ifBlank { target.name } else target.name)
            .put("roll", if (canEditRoll) roll.trim().uppercase(Locale.ROOT).ifBlank { target.roll } else target.roll)
            .put("dept", if (canEditDept) dept.trim().ifBlank { target.dept } else target.dept)
            .put("phone", phone.trim())
            .put("email", if (canEditEmail) email.trim().lowercase(Locale.ROOT).ifBlank { target.email } else target.email)
            .put("year", if (canEditYear) year else target.year)
            .put("photo", if (canEditPhoto) photoDataUri else target.photo)
            .put("notifsEnabled", target.notifsEnabled)
            .put("at", if (target.at > 0L) target.at else System.currentTimeMillis())
        if (target.role.isNotBlank()) updated.put("role", target.role)

        viewModelScope.launch {
            try {
                api.setDoc("profiles", uid, updated)
                api.setDoc("data/users/$uid", "profile", updated)
                if (state.authUser?.uid == uid) {
                    val newProf = parseProfile(uid, updated, uid)
                    _ui.update { it.copy(profile = newProf, adminName = newProf.name.ifBlank { it.adminName }) }
                }
                showToast("Details updated successfully")
                refreshNow(silent = true)
            } catch (e: Exception) {
                showToast("Could not save: ${e.message ?: "error"}")
            }
        }
    }

    fun isManagerTarget(p: UserProfile): Boolean {
        val em = p.email.trim().lowercase(Locale.ROOT)
        if (em == AppConstants.PRIMARY_MANAGER_EMAIL) return true
        if (p.role == "manager") return true
        return _ui.value.allowlist.any { it.email == em && it.role == "manager" }
    }

    fun deleteStudentProfile(student: UserProfile) {
        if (_ui.value.role != UserRole.MANAGER || isManagerTarget(student)) {
            showToast("Cannot remove this profile.")
            return
        }
        viewModelScope.launch {
            try {
                api.deleteDoc("profiles", student.uid)
                try { api.deleteDoc("data/users/${student.uid}", "profile") } catch (_: Exception) { }
                showToast("Student profile removed")
                refreshNow(silent = true)
            } catch (e: Exception) {
                showToast("Could not remove student: ${e.message ?: "error"}")
            }
        }
    }

    // ==================== ADMIN / MANAGER INVENTORY & CLAIMS ====================

    fun addFoundItem(
        cat: String,
        dateStr: String,
        desc: String,
        privateNote: String,
        loc: String,
        finderText: String,
        storage: String,
        locked: Boolean,
        q1: String,
        a1: String,
        q2: String,
        a2: String,
        pick: MapPick?
    ) {
        val state = _ui.value
        if (state.role == UserRole.STUDENT) return

        val trimmedFinder = finderText.trim()
        val matchedFinder = if (trimmedFinder.isNotBlank()) {
            val rollMatch = Regex("\\(([^)]+)\\)$").find(trimmedFinder)?.groupValues?.get(1)
            state.profiles.firstOrNull { p ->
                (rollMatch != null && p.roll.equals(rollMatch, ignoreCase = true)) ||
                    p.name.equals(trimmedFinder, ignoreCase = true)
            }
        } else null

        if (trimmedFinder.isNotBlank() && matchedFinder == null) {
            showToast("No registered student matches that finder. Leave blank or pick a registered student.")
            return
        }

        viewModelScope.launch {
            try {
                val id = api.newId()
                val sens = cat in AppConstants.SENSITIVE
                val dMs = AppConstants.parseDateMillis(dateStr, System.currentTimeMillis())
                val hold = state.holdDays
                val itX = if (pick != null && pick.zone == loc) pick.x else null
                val itY = if (pick != null && pick.zone == loc) pick.y else null

                val base = JSONObject()
                    .put("cat", cat)
                    .put("desc", desc.trim())
                    .put("loc", loc)
                    .put("date", dateStr)
                    .put("foundAt", dMs)
                    .put("holdDays", hold)
                    .put("expiresAt", dMs + hold * AppConstants.DAY_MS)
                    .put("status", "unclaimed")
                if (itX != null && itY != null) {
                    base.put("x", itX).put("y", itY).put("locX", itX).put("locY", itY)
                }

                val priv = JSONObject(base.toString())
                    .put("id", id)
                    .put("privateNote", privateNote.trim())
                    .put("finder", trimmedFinder)
                    .put("finderUid", matchedFinder?.uid ?: "")
                    .put("storage", storage.trim())
                    .put("locked", locked)
                    .put("sensitive", sens)
                    .put("q1", if (sens) "" else q1.trim())
                    .put("a1", if (sens) "" else a1.trim())
                    .put("q2", if (sens) "" else q2.trim())
                    .put("a2", if (sens) "" else a2.trim())
                    .put("loggedBy", state.adminName)

                api.setDoc("itemPrivate", id, priv)
                if (!sens) {
                    val pub = JSONObject(base.toString())
                        .put("q1", priv.optString("q1"))
                        .put("q2", priv.optString("q2"))
                    api.setDoc("items", id, pub)
                }
                showToast("Item logged")
                _ui.update { it.copy(currentTab = "dash") }
                refreshNow(silent = true)
            } catch (e: Exception) {
                showToast("Could not save item: ${e.message ?: "error"}")
            }
        }
    }

    fun updateItemField(item: FoundItem, status: String? = null, disposition: String? = null) {
        viewModelScope.launch {
            try {
                val patch = JSONObject()
                if (status != null) patch.put("status", status)
                if (disposition != null) patch.put("disposition", disposition)
                api.updateDoc("itemPrivate", item.id, patch)
                if (!item.sensitive && status != null) {
                    try { api.updateDoc("items", item.id, JSONObject().put("status", status)) } catch (_: Exception) { }
                }
                showToast("Item updated")
                refreshNow(silent = true)
            } catch (e: Exception) {
                showToast("Could not update item: ${e.message ?: "error"}")
            }
        }
    }

    fun deleteFoundItem(itemId: String) {
        viewModelScope.launch {
            try {
                api.deleteDoc("itemPrivate", itemId)
                try { api.deleteDoc("items", itemId) } catch (_: Exception) { }
                showToast("Item removed")
                refreshNow(silent = true)
            } catch (e: Exception) {
                showToast("Could not remove item: ${e.message ?: "error"}")
            }
        }
    }

    fun updateClaimStatus(claim: ClaimItem, nextStatus: String) {
        viewModelScope.launch {
            try {
                val patch = JSONObject().put("status", nextStatus)
                if ((nextStatus == "approved" || nextStatus == "ready") && claim.handoverCode.isNullOrBlank()) {
                    val otp = (100000 + Random.nextInt(900000)).toString()
                    patch.put("handoverCode", otp)
                        .put("failedAttempts", 0)
                        .put("lockedUntil", 0L)
                        .put("codeCreatedAt", System.currentTimeMillis())
                }
                api.updateDoc("claims", claim.id, patch)

                if (nextStatus == "approved" || nextStatus == "ready") {
                    api.updateDoc("itemPrivate", claim.itemId, JSONObject().put("status", "claimed"))
                    val privItem = _ui.value.privItems.firstOrNull { it.id == claim.itemId }
                    if (privItem != null && !privItem.sensitive) {
                        try { api.updateDoc("items", claim.itemId, JSONObject().put("status", "claimed")) } catch (_: Exception) { }
                    }
                } else if (nextStatus == "rejected") {
                    val otherActive = _ui.value.claims.any {
                        it.itemId == claim.itemId && it.id != claim.id && (it.status == "approved" || it.status == "ready")
                    }
                    if (!otherActive) {
                        api.updateDoc("itemPrivate", claim.itemId, JSONObject().put("status", "unclaimed"))
                        val privItem = _ui.value.privItems.firstOrNull { it.id == claim.itemId }
                        if (privItem != null && !privItem.sensitive) {
                            try { api.updateDoc("items", claim.itemId, JSONObject().put("status", "unclaimed")) } catch (_: Exception) { }
                        }
                    }
                }
                showToast("Claim $nextStatus")
                refreshNow(silent = true)
            } catch (e: Exception) {
                showToast("Could not update claim: ${e.message ?: "error"}")
            }
        }
    }

    fun resetClaimLockout(claim: ClaimItem) {
        if (_ui.value.role != UserRole.MANAGER) return
        viewModelScope.launch {
            try {
                api.updateDoc("claims", claim.id, JSONObject().put("failedAttempts", 0).put("lockedUntil", 0L))
                showToast("Lockout reset by manager")
                refreshNow(silent = true)
            } catch (e: Exception) {
                showToast("Could not reset lockout: ${e.message ?: "error"}")
            }
        }
    }

    fun ensureHandoverCodeForClaim(claim: ClaimItem) {
        if (!claim.handoverCode.isNullOrBlank()) return
        viewModelScope.launch {
            try {
                val otp = (100000 + Random.nextInt(900000)).toString()
                api.updateDoc(
                    "claims",
                    claim.id,
                    JSONObject()
                        .put("handoverCode", otp)
                        .put("failedAttempts", 0)
                        .put("lockedUntil", 0L)
                        .put("codeCreatedAt", System.currentTimeMillis())
                )
                refreshNow(silent = true)
            } catch (_: Exception) {
            }
        }
    }

    suspend fun verifyAndCompleteHandover(
        claim: ClaimItem,
        enteredOtp: String,
        releasedBy: String
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        if (claim.lockedUntil > nowMs) {
            val m = maxOf(1L, (claim.lockedUntil - nowMs + 59_999L) / 60_000L)
            return@withContext Pair(false, "Claim is locked for $m more minute(s) due to 3 failed attempts.")
        }
        val cleanInput = enteredOtp.replace("\\s+".toRegex(), "").trim()
        if (!Regex("^\\d{6}$").matches(cleanInput)) {
            return@withContext Pair(false, "Please enter a valid 6-digit numeric code.")
        }
        val expected = claim.handoverCode?.trim().orEmpty()
        if (expected.isEmpty() || cleanInput != expected) {
            val fails = claim.failedAttempts + 1
            if (fails >= 3) {
                val lockTime = nowMs + 15L * 60_000L
                api.updateDoc("claims", claim.id, JSONObject().put("failedAttempts", fails).put("lockedUntil", lockTime))
                refreshNow(silent = true)
                return@withContext Pair(false, "Incorrect code! 3/3 attempts failed. Claim is now LOCKED for 15 minutes.")
            } else {
                api.updateDoc("claims", claim.id, JSONObject().put("failedAttempts", fails))
                refreshNow(silent = true)
                return@withContext Pair(false, "Incorrect handover code! Attempt $fails of 3. (Locks 15 mins after 3 failures).")
            }
        }

        // OTP matched — record handover & burn code permanently
        val prof = _ui.value.profiles.firstOrNull { it.uid == claim.studentId }
        val hid = api.newId()
        val hJson = JSONObject()
            .put("id", hid)
            .put("claimId", claim.id)
            .put("itemId", claim.itemId)
            .put("itemDesc", claim.itemDesc)
            .put("roll", prof?.roll ?: "")
            .put("studentName", prof?.name ?: "")
            .put("by", releasedBy.trim().ifBlank { _ui.value.adminName })
            .put("idChecked", true)
            .put("codeVerified", true)
            .put("at", nowMs)
        api.setDoc("handovers", hid, hJson)

        val burnPatch = JSONObject()
            .put("status", "collected")
            .put("handoverCode", JSONObject.NULL)
            .put("codeBurnedAt", nowMs)
            .put("failedAttempts", 0)
            .put("lockedUntil", 0L)
        api.updateDoc("claims", claim.id, burnPatch)

        val item = _ui.value.privItems.firstOrNull { it.id == claim.itemId }
        api.updateDoc("itemPrivate", claim.itemId, JSONObject().put("status", "returned"))
        if (item != null && !item.sensitive) {
            try { api.updateDoc("items", claim.itemId, JSONObject().put("status", "returned")) } catch (_: Exception) { }
        }

        // Log return for student finder if eligible
        if (item != null && item.finderUid.isNotBlank() && !item.returnLogged && item.finderUid != claim.studentId) {
            try {
                val retDoc = api.getDoc("returns", item.finderUid)?.data ?: JSONObject().put("count", 0)
                val fName = _ui.value.profiles.firstOrNull { it.uid == item.finderUid }?.name ?: item.finder
                val nextCount = retDoc.optInt("count", 0) + 1
                retDoc.put("uid", item.finderUid)
                    .put("name", fName)
                    .put("count", nextCount)
                    .put("log_${item.id}", JSONObject().put("desc", item.desc).put("at", nowMs))
                api.setDoc("returns", item.finderUid, retDoc)
                api.updateDoc("itemPrivate", item.id, JSONObject().put("returnLogged", true))
            } catch (_: Exception) {
            }
        }
        refreshNow(silent = true)
        return@withContext Pair(true, "Handover verified & recorded! Code burned.")
    }

    // ==================== MANAGER STAFF & SETTINGS ====================

    fun saveStaffMember(oldEmail: String?, newEmail: String, username: String, role: String) {
        if (_ui.value.role != UserRole.MANAGER) return
        val em = newEmail.trim().lowercase(Locale.ROOT)
        if (!em.contains("@")) {
            showToast("Please enter a valid email address.")
            return
        }
        if (oldEmail == AppConstants.PRIMARY_MANAGER_EMAIL && em != AppConstants.PRIMARY_MANAGER_EMAIL) {
            showToast("Primary manager email cannot be changed.")
            return
        }
        viewModelScope.launch {
            try {
                if (!oldEmail.isNullOrBlank() && oldEmail != em) {
                    api.deleteDoc("adminAllowlist", oldEmail)
                }
                val payload = JSONObject()
                    .put("email", em)
                    .put("username", username.trim())
                    .put("role", if (em == AppConstants.PRIMARY_MANAGER_EMAIL) "manager" else role)
                    .put("at", System.currentTimeMillis())
                api.setDoc("adminAllowlist", em, payload)
                showToast("Staff details saved")
                refreshNow(silent = true)
            } catch (e: Exception) {
                showToast("Could not save staff: ${e.message ?: "error"}")
            }
        }
    }

    fun deleteStaffMember(email: String) {
        if (_ui.value.role != UserRole.MANAGER) return
        if (email == AppConstants.PRIMARY_MANAGER_EMAIL || email == _ui.value.authUser?.email?.lowercase(Locale.ROOT)) {
            showToast("Cannot remove this account.")
            return
        }
        viewModelScope.launch {
            try {
                api.deleteDoc("adminAllowlist", email)
                showToast("Staff access revoked")
                refreshNow(silent = true)
            } catch (e: Exception) {
                showToast("Could not remove staff: ${e.message ?: "error"}")
            }
        }
    }

    fun saveHoldDays(days: Int) {
        viewModelScope.launch {
            try {
                api.setDoc("settings", "main", JSONObject().put("holdDays", days))
                _ui.update { it.copy(holdDays = days) }
                showToast("Settings saved ($days days)")
            } catch (e: Exception) {
                showToast("Could not save settings: ${e.message ?: "error"}")
            }
        }
    }

    fun exportMonthlyCsv() {
        val state = _ui.value
        viewModelScope.launch(Dispatchers.IO) {
            try {
                fun q(v: Any?): String = "\"${(v?.toString() ?: "").replace("\"", "\"\"")}\""
                val rows = ArrayList<String>()
                rows.add(listOf("Type", "Category", "Description", "Location", "Date", "Time", "Status", "Storage", "Person / Finder").joinToString(",") { q(it) })
                for (i in state.privItems) {
                    val (d, t) = AppConstants.formatCsvDateTime(i.date, i.foundAt)
                    rows.add(listOf("Found", i.cat, i.desc, i.loc, d, t, i.status, i.storage, i.finder).joinToString(",") { q(it) })
                }
                for (l in state.lostReports) {
                    val (d, t) = AppConstants.formatCsvDateTime(l.whenStr, if (l.whenTs > 0) l.whenTs else l.ts)
                    val student = l.name.ifBlank { "Student" } + if (l.roll.isNotBlank()) " (${l.roll})" else ""
                    rows.add(listOf("Lost", l.cat, l.desc, l.zone, d, t, l.status, "-", student).joinToString(",") { q(it) })
                }
                val csv = "\uFEFF" + rows.joinToString("\r\n")
                val msg = MediaUtils.saveCsvToDownloads(getApplication(), "lost-found-report.csv", csv)
                showToast(msg)
            } catch (e: Exception) {
                showToast("CSV export failed: ${e.message ?: "error"}")
            }
        }
    }

    // ==================== JSON PARSING HELPERS ====================

    private fun parseProfile(id: String, d: JSONObject, fallbackUid: String): UserProfile = UserProfile(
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

    private fun parseFoundItem(id: String, d: JSONObject): FoundItem = FoundItem(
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

    private fun parseLostReport(docId: String, d: JSONObject, fallbackStu: String): LostReport = LostReport(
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

    private fun extractLostReports(docs: List<RawDoc>): List<LostReport> {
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

    private fun parseClaim(id: String, d: JSONObject): ClaimItem = ClaimItem(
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
        codeCreatedAt = d.optLong("codeCreatedAt", 0L)
    )

    private fun parseAllAnswers(docs: List<RawDoc>): Map<String, Map<String, ClaimAnswer>> {
        val result = HashMap<String, Map<String, ClaimAnswer>>()
        for (doc in docs) {
            val perClaim = HashMap<String, ClaimAnswer>()
            val keys = doc.data.keys()
            while (keys.hasNext()) {
                val cid = keys.next()
                val o = doc.data.optJSONObject(cid)
                if (o != null) {
                    perClaim[cid] = ClaimAnswer(o.optString("a1"), o.optString("a2"))
                }
            }
            result[doc.id] = perClaim
        }
        return result
    }

    private fun parseHandover(id: String, d: JSONObject): HandoverRecord = HandoverRecord(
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

    private fun parseAllowlist(docs: List<RawDoc>): List<AdminAllowEntry> {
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

    private fun parseReturnEntries(d: JSONObject?): List<ReturnEntry> {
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
}
