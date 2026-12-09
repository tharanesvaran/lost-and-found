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
import org.json.JSONArray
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
    val instantRealtimeEnabled: Boolean = true,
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
    val broadcasts: List<BroadcastNotice> = emptyList(),
    val notifHistory: List<NotifHistoryEntry> = emptyList(),
    val unreadNotifCount: Int = 0,
    val toastMessage: String? = null,
    val activeBanner: InAppBannerData? = null
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    val api = SupabaseApi(app)
    val notifications = NotificationHelper(app)
    private val notifStore = NotifTrackerStore(app)

    private val _ui = MutableStateFlow(
        AppUiState(
            notifsEnabled = notifications.isEnabled(),
            instantRealtimeEnabled = notifications.isInstantRealtimeEnabled(),
            isDarkTheme = notifications.isDarkTheme()
        )
    )
    val ui: StateFlow<AppUiState> = _ui.asStateFlow()

    private var syncJob: Job? = null

    init {
        notifications.createChannel()
        restoreSession()
        viewModelScope.launch {
            LiveRealtimeBus.liveChangeSignals.collect {
                refreshNow(silent = true)
            }
        }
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
            api.getDoc("data/users/${user.uid}", "profile")?.let { SupabaseParsers.parseProfile(it.id, it.data, user.uid) }
        } catch (_: Exception) {
            null
        }

        if (role == UserRole.STUDENT && existingProfile == null) {
            api.saveRoleState(role, profileReady = false)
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

        api.saveRoleState(role, profileReady = true)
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
                notifsEnabled = notifications.isEnabled(),
                instantRealtimeEnabled = notifications.isInstantRealtimeEnabled()
            )
        }
        syncBackgroundServices()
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

                val prof = SupabaseParsers.parseProfile("profile", pJson, user.uid)
                api.saveRoleState(UserRole.STUDENT, profileReady = true)
                _ui.update {
                    it.copy(
                        needsOnboarding = false,
                        profile = prof,
                        currentTab = "browse"
                    )
                }
                syncBackgroundServices()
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
        val uid = _ui.value.authUser?.uid ?: api.session?.uid
        if (!uid.isNullOrBlank()) notifStore.clearUser(uid)
        SupabaseSyncWorker.cancelAll(getApplication())
        SupabaseRealtimeService.stop(getApplication())
        api.saveRoleState(UserRole.STUDENT, profileReady = false)
        viewModelScope.launch {
            api.signOutRemote()
            _ui.value = AppUiState(
                isLoading = false,
                isLoggedIn = false,
                notifsEnabled = notifications.isEnabled(),
                instantRealtimeEnabled = notifications.isInstantRealtimeEnabled(),
                isDarkTheme = notifications.isDarkTheme(),
                toastMessage = "Signed out successfully"
            )
        }
    }

    private fun syncBackgroundServices() {
        val s = _ui.value
        val activeUser = s.isLoggedIn && !s.needsOnboarding && api.session != null && api.isProfileReady()
        if (activeUser && notifications.isEnabled()) {
            SupabaseSyncWorker.schedulePeriodic(getApplication())
            SupabaseRealtimeService.syncServiceState(getApplication())
        } else {
            SupabaseSyncWorker.cancelAll(getApplication())
            SupabaseRealtimeService.stop(getApplication())
        }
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
                val pubItems = itemsDocs.map { SupabaseParsers.parseFoundItem(it.id, it.data) }.sortedByDescending { it.foundAt }
                val broadcastsDoc = try { api.getDoc("settings", "broadcasts") } catch (_: Exception) { null }
                val broadcastsList = SupabaseParsers.parseBroadcasts(broadcastsDoc?.data)

                val claimsDocs = if (state.role == UserRole.STUDENT) {
                    api.getCollection("claims", "studentId", user.uid)
                } else {
                    api.getCollection("claims")
                }
                val claimsList = claimsDocs.map { SupabaseParsers.parseClaim(it.id, it.data) }.sortedByDescending { it.ts }

                val myReturnDoc = try { api.getDoc("returns", user.uid) } catch (_: Exception) { null }
                val returnsList = SupabaseParsers.parseReturnEntries(myReturnDoc?.data)

                if (state.role == UserRole.STUDENT) {
                    val userDocs = api.getCollection("data/users/${user.uid}")
                    val profDoc = userDocs.firstOrNull { it.id == "profile" }
                    val updatedProfile = profDoc?.let { SupabaseParsers.parseProfile(it.id, it.data, user.uid) } ?: state.profile
                    val myLost = userDocs.filter { it.id != "profile" && it.data.optString("kind") == "lost" }
                        .map { SupabaseParsers.parseLostReport(it.id, it.data, user.uid) }
                        .sortedByDescending { it.ts }

                    val hist = notifStore.getHistory(user.uid)
                    _ui.update {
                        it.copy(
                            isSyncing = false,
                            holdDays = holdDays,
                            profile = updatedProfile,
                            publicItems = pubItems,
                            myLostReports = myLost,
                            claims = claimsList,
                            myReturns = returnsList,
                            broadcasts = broadcastsList,
                            notifHistory = hist,
                            unreadNotifCount = hist.count { h -> !h.read }
                        )
                    }
                    val alerts = NotifEvaluator.evaluateStudent(notifStore, user.uid, pubItems, myLost, claimsList, broadcastsList)
                    dispatchPendingNotifications(alerts)
                } else {
                    val privDocs = api.getCollection("itemPrivate")
                    val privItems = privDocs.map { SupabaseParsers.parseFoundItem(it.id, it.data) }.sortedByDescending { it.foundAt }
                    val ansDocs = api.getCollection("claimAnswers")
                    val answersMap = SupabaseParsers.parseAllAnswers(ansDocs)
                    val lostDocs = api.getCollection("lost")
                    val allLost = SupabaseParsers.extractLostReports(lostDocs)
                    val profDocs = api.getCollection("profiles")
                    val profilesList = profDocs.map { SupabaseParsers.parseProfile(it.id, it.data, it.id) }
                    val handoverDocs = api.getCollection("handovers")
                    val handoversList = handoverDocs.map { SupabaseParsers.parseHandover(it.id, it.data) }.sortedByDescending { it.at }
                    val allowDocs = api.getCollection("adminAllowlist")
                    val allowList = SupabaseParsers.parseAllowlist(allowDocs)

                    val hist = notifStore.getHistory(user.uid)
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
                            myReturns = returnsList,
                            broadcasts = broadcastsList,
                            notifHistory = hist,
                            unreadNotifCount = hist.count { h -> !h.read }
                        )
                    }
                    sweepExpiredItems(privItems)
                    val alerts = NotifEvaluator.evaluateAdmin(notifStore, user.uid, allLost, privItems, claimsList, profilesList)
                    dispatchPendingNotifications(alerts)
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
        val uid = _ui.value.authUser?.uid ?: api.session?.uid
        if (!uid.isNullOrBlank()) {
            notifStore.appendHistory(uid, title, body, isAlert, targetTab)
        }
        val hist = if (!uid.isNullOrBlank()) notifStore.getHistory(uid) else _ui.value.notifHistory
        _ui.update {
            it.copy(
                notifHistory = hist,
                unreadNotifCount = hist.count { h -> !h.read },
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

    fun markAllNotificationsRead() {
        val uid = _ui.value.authUser?.uid ?: api.session?.uid ?: return
        notifStore.markAllHistoryRead(uid)
        val hist = notifStore.getHistory(uid)
        _ui.update { it.copy(notifHistory = hist, unreadNotifCount = 0) }
    }

    fun clearNotificationHistory() {
        val uid = _ui.value.authUser?.uid ?: api.session?.uid ?: return
        notifStore.clearHistory(uid)
        _ui.update { it.copy(notifHistory = emptyList(), unreadNotifCount = 0) }
        showToast("Notification history cleared")
    }

    fun sendBroadcastNotice(title: String, body: String) {
        val state = _ui.value
        if (state.role == UserRole.STUDENT) return
        val cleanBody = body.trim()
        val cleanTitle = title.trim().ifBlank { "Campus Notice" }
        if (cleanBody.isBlank()) {
            showToast("Enter an instruction or message first.")
            return
        }
        viewModelScope.launch {
            try {
                val entry = BroadcastNotice(
                    id = api.newId(),
                    title = cleanTitle,
                    body = cleanBody,
                    by = state.adminName.ifBlank { "Admin" },
                    at = System.currentTimeMillis()
                )
                val existingDoc = try { api.getDoc("settings", "broadcasts") } catch (_: Exception) { null }
                val existing = SupabaseParsers.parseBroadcasts(existingDoc?.data)
                val nextList = (listOf(entry) + existing).take(25)
                val arr = JSONArray()
                for (b in nextList) {
                    arr.put(
                        JSONObject()
                            .put("id", b.id)
                            .put("title", b.title)
                            .put("body", b.body)
                            .put("by", b.by)
                            .put("at", b.at)
                    )
                }
                api.setDoc("settings", "broadcasts", JSONObject().put("list", arr).put("updatedAt", System.currentTimeMillis()))
                _ui.update { it.copy(broadcasts = nextList) }
                showToast("Broadcast sent to all students")
            } catch (e: Exception) {
                showToast("Could not send broadcast: ${e.message ?: "error"}")
            }
        }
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

    private fun dispatchPendingNotifications(alerts: List<PendingAppNotification>) {
        for (n in alerts) {
            triggerAppNotification(n.title, n.body, isAlert = n.isAlert, targetTab = n.targetTab)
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
        syncBackgroundServices()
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

    fun toggleInstantRealtime(enabled: Boolean) {
        notifications.setInstantRealtimeEnabled(enabled)
        _ui.update { it.copy(instantRealtimeEnabled = enabled) }
        syncBackgroundServices()
        showToast(
            if (enabled) "Instant 24/7 Supabase alerts enabled"
            else "Switched to battery-saver background checks"
        )
    }

    fun submitClaim(item: FoundItem, ans1: String, ans2: String) {
        val uid = _ui.value.authUser?.uid ?: return
        val alreadyClaimed = _ui.value.claims.any { it.itemId == item.id && it.studentId == uid }
        if (alreadyClaimed) {
            showToast("You already submitted a claim for this item. Visit the admin office if needed.")
            return
        }
        val activeStatuses = setOf("requested", "in_person", "approved", "ready")
        val activeCount = _ui.value.claims.count { it.studentId == uid && it.status in activeStatuses }
        if (activeCount >= AppConstants.MAX_ACTIVE_CLAIMS) {
            showToast("Limit reached: maximum ${AppConstants.MAX_ACTIVE_CLAIMS} active claim requests allowed.")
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
                    val newProf = SupabaseParsers.parseProfile(uid, updated, uid)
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

    fun updateClaimStatus(claim: ClaimItem, nextStatus: String, rejectReason: String? = null) {
        if ((nextStatus == "approved" || nextStatus == "ready") && _ui.value.claims.any {
                it.itemId == claim.itemId && it.id != claim.id && it.status in setOf("approved", "ready", "collected")
            }
        ) {
            showToast("Another claim is already approved for this item. Decline it first to switch.")
            return
        }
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
                if (nextStatus == "rejected") {
                    patch.put("handoverCode", JSONObject.NULL)
                        .put("failedAttempts", 0)
                        .put("lockedUntil", 0L)
                        .put("rejectReason", rejectReason ?: "Not verified as original owner during staff review.")
                }
                api.updateDoc("claims", claim.id, patch)

                if (nextStatus == "approved" || nextStatus == "ready") {
                    api.updateDoc("itemPrivate", claim.itemId, JSONObject().put("status", "claimed"))
                    val privItem = _ui.value.privItems.firstOrNull { it.id == claim.itemId }
                    if (privItem != null && !privItem.sensitive) {
                        try { api.updateDoc("items", claim.itemId, JSONObject().put("status", "claimed")) } catch (_: Exception) { }
                    }
                    // Auto-reject competing requested/in_person claims for this same item
                    val competing = _ui.value.claims.filter {
                        it.itemId == claim.itemId && it.id != claim.id && (it.status == "requested" || it.status == "in_person")
                    }
                    for (other in competing) {
                        try {
                            api.updateDoc(
                                "claims",
                                other.id,
                                JSONObject()
                                    .put("status", "rejected")
                                    .put("rejectReason", "Another claimant was verified for this item.")
                            )
                        } catch (_: Exception) { }
                    }
                } else if (nextStatus == "rejected") {
                    val otherActive = _ui.value.claims.any {
                        it.itemId == claim.itemId && it.id != claim.id && it.status in setOf("approved", "ready", "collected")
                    }
                    if (!otherActive) {
                        api.updateDoc("itemPrivate", claim.itemId, JSONObject().put("status", "unclaimed"))
                        val privItem = _ui.value.privItems.firstOrNull { it.id == claim.itemId }
                        if (privItem != null && !privItem.sensitive) {
                            try { api.updateDoc("items", claim.itemId, JSONObject().put("status", "unclaimed")) } catch (_: Exception) { }
                        }
                    }
                }
                showToast(
                    when (nextStatus) {
                        "in_person" -> "Held for in-person proof"
                        "rejected" -> "Claim declined"
                        else -> "Claim $nextStatus"
                    }
                )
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

        val competing = _ui.value.claims.filter {
            it.itemId == claim.itemId && it.id != claim.id && (it.status == "requested" || it.status == "in_person")
        }
        for (other in competing) {
            try {
                api.updateDoc(
                    "claims",
                    other.id,
                    JSONObject().put("status", "rejected").put("rejectReason", "Item handed over to verified owner.")
                )
            } catch (_: Exception) { }
        }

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
}
