package com.college.lostandfound

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotificationPermission()
        handleIncomingIntent(intent)

        setContent {
            val state by vm.ui.collectAsState()
            val view = LocalView.current
            val dark = state.isDarkTheme

            SideEffect {
                val window = (view.context as? Activity)?.window ?: return@SideEffect
                window.statusBarColor = (if (dark) Color(0xFF0B1413) else BrandTeal).toArgb()
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
            }

            LostFoundTheme(darkTheme = dark) {
                LostFoundRootScreen(
                    state = state,
                    vm = vm,
                    onGoogleSignIn = { launchGoogleCustomTab() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        LiveRealtimeBus.isUiActive = true
        val s = vm.ui.value
        if (s.isLoggedIn && !s.needsOnboarding) {
            SupabaseRealtimeService.syncServiceState(this)
        }
    }

    override fun onStop() {
        super.onStop()
        LiveRealtimeBus.isUiActive = false
        val s = vm.ui.value
        if (s.isLoggedIn && !s.needsOnboarding && s.notifsEnabled) {
            SupabaseSyncWorker.scheduleQuickCatchup(this)
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val data = intent?.data
        if (data != null && data.scheme == "com.college.lostandfound" && data.host == "auth-callback") {
            vm.handleOAuthRedirect(data)
        }
        val targetTab = intent?.getStringExtra("target_tab")
        if (!targetTab.isNullOrBlank()) {
            vm.switchTab(targetTab)
        }
    }

    private fun launchGoogleCustomTab() {
        val url = vm.api.buildGoogleOAuthUrl()
        val customTabs = CustomTabsIntent.Builder()
            .setShowTitle(true)
            .build()
        customTabs.launchUrl(this, Uri.parse(url))
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LostFoundRootScreen(
    state: AppUiState,
    vm: MainViewModel,
    onGoogleSignIn: () -> Unit
) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.toastMessage) {
        state.toastMessage?.let { msg ->
            snackbar.showSnackbar(msg)
            vm.clearToast()
        }
    }

    var claimingItem by remember { mutableStateOf<FoundItem?>(null) }
    var handoverClaim by remember { mutableStateOf<ClaimItem?>(null) }
    var editTarget by remember { mutableStateOf<Pair<UserProfile, Boolean>?>(null) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var showExitConfirm by remember { mutableStateOf(false) }
    var showMoreAdminMenu by remember { mutableStateOf(false) }
    var showNotifHistory by remember { mutableStateOf(false) }

    val homeTab = if (state.role == UserRole.STUDENT) "browse" else "dash"

    BackHandler(enabled = state.isLoggedIn && !state.needsOnboarding) {
        when {
            claimingItem != null -> claimingItem = null
            handoverClaim != null -> handoverClaim = null
            editTarget != null -> editTarget = null
            state.currentTab != homeTab -> vm.switchTab(homeTab)
            else -> showExitConfirm = true
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when {
            state.isLoading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("Loading Lost & Found...", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            !state.isLoggedIn -> {
                Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { pad ->
                    Box(Modifier.padding(pad).fillMaxSize()) {
                        LoginScreen(onGoogleSignIn = onGoogleSignIn)
                    }
                }
            }
            state.needsOnboarding && state.authUser != null -> {
                Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { pad ->
                    Box(Modifier.padding(pad).fillMaxSize()) {
                        OnboardingScreen(authUser = state.authUser) { n, r, p, y, d ->
                            vm.completeOnboarding(n, r, p, y, d)
                        }
                    }
                }
            }
            else -> {
                val isStaff = state.role != UserRole.STUDENT
                val isManager = state.role == UserRole.MANAGER
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbar) },
                    topBar = {
                        TopAppBar(
                            title = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Lost & Found", fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
                                    if (isStaff) {
                                        StatusPill(
                                            if (isManager) "Manager" else "Admin",
                                            MaterialTheme.colorScheme.primaryContainer,
                                            MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            },
                            actions = {
                                IconButton(onClick = { showNotifHistory = true }) {
                                    BadgedBox(
                                        badge = {
                                            if (state.unreadNotifCount > 0) {
                                                Badge {
                                                    Text(
                                                        if (state.unreadNotifCount > 9) "9+" else "${state.unreadNotifCount}",
                                                        fontSize = 10.sp
                                                    )
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Default.Notifications, contentDescription = "Notification history")
                                    }
                                }
                                IconButton(onClick = { vm.refreshNow(silent = false) }) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                                }
                                IconButton(onClick = { vm.toggleTheme() }) {
                                    Icon(
                                        if (state.isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                                        contentDescription = "Toggle theme"
                                    )
                                }
                                if (isStaff) {
                                    Box {
                                        IconButton(onClick = { showMoreAdminMenu = true }) {
                                            Icon(Icons.Default.MoreVert, contentDescription = "More tools")
                                        }
                                        DropdownMenu(expanded = showMoreAdminMenu, onDismissRequest = { showMoreAdminMenu = false }) {
                                            DropdownMenuItem(
                                                text = { Text("Add Found Item") },
                                                leadingIcon = { Icon(Icons.Default.AddCircleOutline, null) },
                                                onClick = { showMoreAdminMenu = false; vm.switchTab("add") }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Send SMS Alert") },
                                                leadingIcon = { Icon(Icons.Default.Sms, null) },
                                                onClick = { showMoreAdminMenu = false; vm.switchTab("sms") }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Broadcast Notice") },
                                                leadingIcon = { Icon(Icons.Default.Campaign, null) },
                                                onClick = { showMoreAdminMenu = false; vm.switchTab("broadcast") }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Reports, CSV & Settings") },
                                                leadingIcon = { Icon(Icons.Default.BarChart, null) },
                                                onClick = { showMoreAdminMenu = false; vm.switchTab("reports") }
                                            )
                                            if (isManager) {
                                                DropdownMenuItem(
                                                    text = { Text("Manage Staff") },
                                                    leadingIcon = { Icon(Icons.Default.AdminPanelSettings, null) },
                                                    onClick = { showMoreAdminMenu = false; vm.switchTab("admins") }
                                                )
                                            }
                                            DropdownMenuItem(
                                                text = { Text("My Profile") },
                                                leadingIcon = { Icon(Icons.Default.Person, null) },
                                                onClick = { showMoreAdminMenu = false; vm.switchTab("profile") }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Sign Out", color = BadRed) },
                                                leadingIcon = { Icon(Icons.Default.Logout, null, tint = BadRed) },
                                                onClick = { showMoreAdminMenu = false; showSignOutConfirm = true }
                                            )
                                        }
                                    }
                                } else {
                                    IconButton(onClick = { showSignOutConfirm = true }) {
                                        Icon(Icons.Default.Logout, contentDescription = "Sign out")
                                    }
                                }
                            }
                        )
                    },
                    bottomBar = {
                        NavigationBar {
                            if (!isStaff) {
                                val openLost = state.myLostReports.filter { it.status != "resolved" }
                                val unclaimed = state.publicItems.filter { it.status == "unclaimed" }
                                val matchBadge = remember(openLost, unclaimed) { CampusMatcher.findMatches(openLost, unclaimed).size }
                                val readyBadge = state.claims.count { it.studentId == state.authUser?.uid && it.status == "ready" }

                                NavTabItem("browse", "Browse", Icons.Default.Search, state.currentTab, 0) { vm.switchTab(it) }
                                NavTabItem("matches", "Matches", Icons.Default.AutoAwesome, state.currentTab, matchBadge) { vm.switchTab(it) }
                                NavTabItem("lostrep", "Report", Icons.Default.AddLocationAlt, state.currentTab, 0) { vm.switchTab(it) }
                                NavTabItem("myclaims", "Claims", Icons.Default.VerifiedUser, state.currentTab, readyBadge) { vm.switchTab(it) }
                                NavTabItem("profile", "Profile", Icons.Default.Person, state.currentTab, 0) { vm.switchTab(it) }
                            } else {
                                val pendingClaims = state.claims.count { it.status == "requested" }
                                val openLost = state.lostReports.filter { it.status != "resolved" }
                                val unclaimed = state.privItems.filter { it.status == "unclaimed" }
                                val matchBadge = remember(openLost, unclaimed) { CampusMatcher.findMatches(openLost, unclaimed).size }

                                NavTabItem("dash", "Dash", Icons.Default.Home, state.currentTab, 0) { vm.switchTab(it) }
                                NavTabItem("claims", "Claims", Icons.Default.FactCheck, state.currentTab, pendingClaims) { vm.switchTab(it) }
                                NavTabItem("matches", "Matches", Icons.Default.AutoAwesome, state.currentTab, matchBadge) { vm.switchTab(it) }
                                NavTabItem("students", "Students", Icons.Default.Group, state.currentTab, 0) { vm.switchTab(it) }
                                NavTabItem("profile", "Profile", Icons.Default.Person, state.currentTab, 0) { vm.switchTab(it) }
                            }
                        }
                    }
                ) { pad ->
                    Box(modifier = Modifier.padding(pad).fillMaxSize()) {
                        if (!isStaff) {
                            when (state.currentTab) {
                                "browse" -> BrowseFoundTab(state, vm) { claimingItem = it }
                                "matches" -> StudentMatchesTab(state, vm) { claimingItem = it }
                                "lostrep" -> ReportLostTab(vm)
                                "myclaims" -> MyClaimsTab(state, vm)
                                "profile" -> ProfileTab(state, vm) {
                                    state.profile?.let { p -> editTarget = Pair(p, true) }
                                }
                                else -> BrowseFoundTab(state, vm) { claimingItem = it }
                            }
                        } else {
                            when (state.currentTab) {
                                "dash" -> AdminDashboardTab(state, vm)
                                "add" -> AddFoundItemTab(state, vm)
                                "claims" -> AdminClaimsTab(state, vm) { handoverClaim = it }
                                "matches" -> AdminMatchesTab(state)
                                "students" -> StudentsDirectoryTab(state, vm) { stu -> editTarget = Pair(stu, false) }
                                "admins" -> AdminsManageTab(state, vm)
                                "sms" -> AdminSmsTab(state)
                                "broadcast" -> AdminBroadcastTab(state, vm)
                                "reports" -> AdminToolsTab(state, vm)
                                "profile" -> ProfileTab(state, vm) {
                                    state.profile?.let { p -> editTarget = Pair(p, true) }
                                }
                                else -> AdminDashboardTab(state, vm)
                            }
                        }

                        // Real-time in-app notification banner overlay
                        Box(modifier = Modifier.align(Alignment.TopCenter)) {
                            InAppBannerOverlay(
                                banner = state.activeBanner,
                                onTap = { b ->
                                    b.targetTab?.let { vm.switchTab(it) }
                                    vm.dismissBanner()
                                },
                                onDismiss = { vm.dismissBanner() }
                            )
                        }
                    }
                }
            }
        }
    }

    claimingItem?.let { item ->
        ClaimItemDialog(
            item = item,
            onTypingStarted = { vm.sendClaimTypingNotification(item.desc) },
            onSubmit = { a1, a2 ->
                vm.submitClaim(item, a1, a2)
                claimingItem = null
            },
            onDismiss = { claimingItem = null }
        )
    }

    handoverClaim?.let { claim ->
        val freshClaim = state.claims.firstOrNull { it.id == claim.id } ?: claim
        val claimant = state.profiles.firstOrNull { it.uid == freshClaim.studentId }
        HandoverVerifyDialog(
            claim = freshClaim,
            claimant = claimant,
            state = state,
            vm = vm,
            onDismiss = { handoverClaim = null }
        )
    }

    editTarget?.let { (target, isSelf) ->
        EditProfileDialog(
            target = target,
            isSelf = isSelf,
            state = state,
            vm = vm,
            onDismiss = { editTarget = null }
        )
    }

    if (showNotifHistory) {
        CloseableDialog(
            title = "Notifications (Last 7 days)",
            subtitle = "Recent alerts kept automatically for 7 days.",
            onDismiss = { showNotifHistory = false }
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.notifHistory.isEmpty()) {
                    Text(
                        "No notifications in the last 7 days.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    state.notifHistory.forEach { n ->
                        Surface(
                            onClick = {
                                vm.markAllNotificationsRead()
                                n.targetTab?.let { vm.switchTab(it) }
                                showNotifHistory = false
                            },
                            color = if (n.read) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(n.title, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                                    Text(
                                        AppConstants.formatDateTimeDisplay(null, n.ts),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(n.body, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                if (state.notifHistory.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { vm.markAllNotificationsRead() }) { Text("Mark all read", fontSize = 12.sp) }
                        TextButton(onClick = { vm.clearNotificationHistory() }) { Text("Clear", color = BadRed, fontSize = 12.sp) }
                    }
                }
            }
        }
    }

    if (showSignOutConfirm) {
        CloseableDialog(
            title = "Confirm Log Out",
            subtitle = "You will return to the Google Sign-In screen.",
            onDismiss = { showSignOutConfirm = false }
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showSignOutConfirm = false }) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        showSignOutConfirm = false
                        vm.signOut()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BadRed)
                ) { Text("Log Out") }
            }
        }
    }

    if (showExitConfirm) {
        val activity = LocalContext.current as? Activity
        CloseableDialog(
            title = "Exit App",
            subtitle = "Are you sure you want to close College Lost & Found?",
            onDismiss = { showExitConfirm = false }
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showExitConfirm = false }) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    showExitConfirm = false
                    activity?.finish()
                }) { Text("Exit") }
            }
        }
    }
}

@Composable
private fun RowScope.NavTabItem(
    key: String,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    current: String,
    badgeCount: Int,
    onSelect: (String) -> Unit
) {
    NavigationBarItem(
        selected = current == key,
        onClick = { onSelect(key) },
        icon = {
            BadgedBox(
                badge = {
                    if (badgeCount > 0) {
                        Badge(containerColor = HotCoral, contentColor = Color.White) {
                            Text("$badgeCount", fontSize = 10.sp)
                        }
                    }
                }
            ) {
                Icon(icon, contentDescription = label)
            }
        },
        label = { Text(label, fontSize = 10.5.sp, maxLines = 1) }
    )
}

@Composable
fun ClaimItemDialog(
    item: FoundItem,
    onTypingStarted: () -> Unit,
    onSubmit: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var a1 by remember { mutableStateOf("") }
    var a2 by remember { mutableStateOf("") }
    var notified by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }

    fun handleTyping(newVal: String) {
        if (!notified && newVal.trim().isNotEmpty()) {
            notified = true
            onTypingStarted()
        }
    }

    CloseableDialog(
        title = "Claim: ${item.desc}",
        subtitle = "Answer so staff can verify you are the true owner.",
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = a1,
                onValueChange = {
                    a1 = it
                    handleTyping(it)
                },
                label = { Text(item.q1.ifBlank { "Describe a secret detail of this item" }) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            if (item.q2.isNotBlank()) {
                OutlinedTextField(
                    value = a2,
                    onValueChange = {
                        a2 = it
                        handleTyping(it)
                    },
                    label = { Text(item.q2) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (err.isNotBlank()) Text(err, color = BadRed, fontSize = 12.sp)
            Button(
                onClick = {
                    if (a1.isBlank() || (item.q2.isNotBlank() && a2.isBlank())) {
                        err = "Please answer all verification questions."
                    } else {
                        onSubmit(a1, a2)
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(46.dp)
            ) {
                Text("Send claim request", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun HandoverVerifyDialog(
    claim: ClaimItem,
    claimant: UserProfile?,
    state: AppUiState,
    vm: MainViewModel,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val nowMs = System.currentTimeMillis()
    val isLocked = claim.lockedUntil > nowMs
    val lockMins = if (isLocked) maxOf(1L, (claim.lockedUntil - nowMs + 59_999L) / 60_000L) else 0L

    var staffName by remember { mutableStateOf(state.adminName) }
    var otpInput by remember { mutableStateOf("") }
    var idChecked by remember { mutableStateOf(false) }
    var errMsg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    CloseableDialog(
        title = "Record handover",
        subtitle = "Verify student face, College ID card & 6-digit handover OTP.",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Prominent student photo identity verification card
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AvatarCircle(
                        name = claimant?.name ?: "Student",
                        photoDataUri = claimant?.photo,
                        size = 64.dp
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(claimant?.name ?: "Student", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            "${claimant?.roll ?: "No roll"}${claimant?.dept?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""}${claimant?.year?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!claimant?.photo.isNullOrBlank()) {
                            StatusPill("Verified profile photo", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
                        } else {
                            Text("No profile photo uploaded", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            if (isLocked) {
                Surface(color = Color(0xFFFEE2E2), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Claim is Locked: 3 failed OTP attempts were entered. Blocked for $lockMins more minute(s).",
                            color = BadRed,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp
                        )
                        if (state.role == UserRole.MANAGER) {
                            Button(
                                onClick = { vm.resetClaimLockout(claim) },
                                colors = ButtonDefaults.buttonColors(containerColor = BadRed),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text("Reset lockout (Manager override)", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = staffName,
                onValueChange = { staffName = it },
                label = { Text("Released by") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = otpInput,
                onValueChange = { v -> otpInput = v.filter { it.isDigit() }.take(6) },
                enabled = !isLocked && !busy,
                label = { Text("Student 6-digit Handover OTP") },
                placeholder = { Text("582914") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 6.sp,
                    textAlign = TextAlign.Center
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            if (claim.failedAttempts > 0) {
                Text("Failed attempts: ${claim.failedAttempts}/3", color = BadRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = idChecked, onCheckedChange = { idChecked = it }, enabled = !isLocked)
                Text("College ID card & face checked against student", fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }

            if (errMsg.isNotBlank()) {
                Text(errMsg, color = BadRed, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }

            Button(
                onClick = {
                    if (!idChecked) {
                        errMsg = "Please confirm College ID card verification."
                        return@Button
                    }
                    busy = true
                    errMsg = ""
                    scope.launch {
                        val (ok, msg) = vm.verifyAndCompleteHandover(claim, otpInput, staffName)
                        busy = false
                        if (ok) {
                            onDismiss()
                        } else {
                            errMsg = msg
                        }
                    }
                },
                enabled = !isLocked && !busy,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(if (busy) "Verifying..." else "Confirm handover", fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = {
                    vm.updateClaimStatus(
                        claim,
                        "rejected",
                        "Not identified as original owner during real-time desk verification."
                    )
                    onDismiss()
                },
                enabled = !busy,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = BadRed),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(44.dp)
            ) {
                Text("Decline (Not original owner)", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun EditProfileDialog(
    target: UserProfile,
    isSelf: Boolean,
    state: AppUiState,
    vm: MainViewModel,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val isManager = state.role == UserRole.MANAGER
    val isStaff = state.role != UserRole.STUDENT

    val canEditName = if (isSelf) isStaff else isStaff
    val canEditRoll = if (isSelf) isManager else isStaff
    val canEditDept = isStaff
    val canEditEmail = isManager
    val canEditPhoto = isManager
    val canEditYear = !(isSelf && isStaff)

    var name by remember { mutableStateOf(target.name) }
    var roll by remember { mutableStateOf(target.roll) }
    var dept by remember { mutableStateOf(target.dept) }
    var phone by remember { mutableStateOf(target.phone) }
    var email by remember { mutableStateOf(target.email) }
    var year by remember { mutableStateOf(target.year) }
    var photo by remember { mutableStateOf(target.photo) }
    var photoErr by remember { mutableStateOf("") }
    var processingPhoto by remember { mutableStateOf(false) }

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    fun processImageUri(uri: Uri) {
        processingPhoto = true
        photoErr = ""
        scope.launch {
            try {
                val compressed = withContext(Dispatchers.IO) {
                    MediaUtils.compressUriToProfilePhotoBase64(ctx, uri)
                }
                photo = compressed
            } catch (e: Exception) {
                photoErr = e.message ?: "Could not process image."
            } finally {
                processingPhoto = false
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) processImageUri(uri)
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val cap = pendingCameraUri
        if (ok && cap != null) processImageUri(cap)
    }
    val cameraPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            val uri = MediaUtils.createCameraTempUri(ctx)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } else {
            photoErr = "Camera permission is needed to take a photo."
        }
    }

    val title = when {
        isSelf && isManager -> "Edit manager profile"
        isSelf && isStaff -> "Edit staff profile"
        isSelf -> "Edit your profile"
        else -> "Edit student details"
    }

    CloseableDialog(
        title = title,
        subtitle = if (canEditPhoto) "Manager controls: update details and profile photo." else "Verified fields and photo are locked to Manager.",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Profile Photo Card (Manager editable via Gallery OR Camera, with Remove button)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AvatarCircle(name = name, photoDataUri = photo, size = 60.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            if (canEditPhoto) "Profile photo (Manager Editable)" else "Profile photo (Locked · Manager only)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        if (canEditPhoto) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { galleryLauncher.launch("image/*") },
                                    enabled = !processingPhoto,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(if (photo.isNotBlank()) "Gallery" else "Add Photo", fontSize = 11.5.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                            val uri = MediaUtils.createCameraTempUri(ctx)
                                            pendingCameraUri = uri
                                            cameraLauncher.launch(uri)
                                        } else {
                                            cameraPermLauncher.launch(Manifest.permission.CAMERA)
                                        }
                                    },
                                    enabled = !processingPhoto,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("Camera", fontSize = 11.5.sp)
                                }
                                if (photo.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = { photo = "" },
                                        enabled = !processingPhoto,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("Remove", color = BadRed, fontSize = 11.5.sp)
                                    }
                                }
                            }
                        } else {
                            Text("Only the manager can add, edit, or remove photos.", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (photoErr.isNotBlank()) Text(photoErr, color = BadRed, fontSize = 12.sp)

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                enabled = canEditName,
                readOnly = !canEditName,
                label = { Text(if (canEditName) "Full name" else "Full name (Locked)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = roll,
                onValueChange = { roll = it },
                enabled = canEditRoll,
                readOnly = !canEditRoll,
                label = { Text(if (canEditRoll) "Roll / Title" else "Roll / Title (Locked)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("Contact phone") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                enabled = canEditEmail,
                readOnly = !canEditEmail,
                label = { Text(if (canEditEmail) "Gmail address (Manager Editable)" else "Gmail address (Locked · Manager only)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            if (canEditYear) {
                DropdownField("Year of study", year.ifBlank { "Select" }, AppConstants.YEARS, { year = it })
            }
            OutlinedTextField(
                value = dept,
                onValueChange = { dept = it },
                enabled = canEditDept,
                readOnly = !canEditDept,
                label = { Text(if (canEditDept) "Department" else "Department (Locked)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    vm.saveEditedProfile(target, isSelf, name, roll, dept, phone, email, year, photo)
                    onDismiss()
                },
                enabled = !processingPhoto,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(if (processingPhoto) "Processing photo..." else "Save changes", fontWeight = FontWeight.Bold)
            }
        }
    }
}
