package com.college.lostandfound

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun LoginScreen(onGoogleSignIn: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(BrandTeal),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Search, contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text("College Lost & Found", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            "Lost it? Found it. Back to you.",
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = HotCoral
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Central campus portal to report misplaced belongings, match with handed-in items, and verify pickup securely.",
            fontSize = 13.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(26.dp))
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Sign In", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Use your Google account to access Student, Staff, or Manager portal.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = onGoogleSignIn,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(Icons.Default.Login, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text("Continue with Google", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Opens secure browser sign-in and routes directly back to the app.",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Central Admin Office", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                    "Ground Floor, Main Administration Building · Mon–Fri: 9:00 AM – 4:30 PM",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "All handovers verify Student Profile Photo, College ID Card, and 6-digit OTP.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun OnboardingScreen(
    authUser: AuthUser,
    onSubmit: (name: String, roll: String, phone: String, year: String, dept: String) -> Unit
) {
    var name by remember { mutableStateOf(authUser.name) }
    var roll by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var dept by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Set up your profile", fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "Shown only to the admin office so staff can contact you about your items.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Full name") }, singleLine = true,
                    shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = roll, onValueChange = { roll = it },
                    label = { Text("Roll number (e.g. 23IT104)") }, singleLine = true,
                    shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone, onValueChange = { phone = it },
                    label = { Text("Phone number") }, singleLine = true,
                    shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = authUser.email, onValueChange = {},
                    readOnly = true, enabled = false,
                    label = { Text("Gmail address (Verified Google Account)") },
                    shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()
                )
                DropdownField("Year of study", year.ifBlank { "Select year" }, AppConstants.YEARS, { year = it })
                OutlinedTextField(
                    value = dept, onValueChange = { dept = it },
                    label = { Text("Department (e.g. Information Technology)") }, singleLine = true,
                    shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()
                )
                if (err.isNotBlank()) {
                    Text(err, color = MaterialTheme.colorScheme.error, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = {
                        if (name.isBlank() || roll.isBlank() || phone.isBlank() || year.isBlank() || dept.isBlank()) {
                            err = "Please complete all fields."
                        } else {
                            err = ""
                            onSubmit(name, roll, phone, year, dept)
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Save and continue", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun BrowseFoundTab(
    state: AppUiState,
    vm: MainViewModel,
    onOpenClaim: (FoundItem) -> Unit
) {
    val avail = remember(state.publicItems) {
        state.publicItems.filter { it.status == "unclaimed" || it.status == "claimed" }
    }
    val cats = remember(avail) { listOf("all") + avail.map { it.cat }.distinct() }
    val q = state.browseQuery.lowercase().trim()
    val filtered = remember(avail, state.browseFilter, q) {
        avail.filter { i ->
            (state.browseFilter == "all" || i.cat == state.browseFilter) &&
                (q.isEmpty() || "${i.desc} ${i.cat} ${i.loc}".lowercase().contains(q))
        }
    }
    val myClaimsByItem = remember(state.claims, state.authUser) {
        state.claims.filter { it.studentId == state.authUser?.uid }.associateBy { it.itemId }
    }
    val activeClaimCount = remember(state.claims, state.authUser) {
        val activeSet = setOf("requested", "in_person", "approved", "ready")
        state.claims.count { it.studentId == state.authUser?.uid && it.status in activeSet }
    }
    val myMatches = remember(state.myLostReports, avail) {
        CampusMatcher.findMatches(state.myLostReports.filter { it.status != "resolved" }, avail.filter { it.status == "unclaimed" })
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                "Found items",
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                "Hello ${(state.profile?.name ?: state.authUser?.name ?: "").split(" ").firstOrNull().orEmpty()}. Spot yours? Tap \"This is mine\".",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (activeClaimCount >= AppConstants.MAX_ACTIVE_CLAIMS) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = WarnAmber)
                        Text(
                            "Active claim limit reached ($activeClaimCount/${AppConstants.MAX_ACTIVE_CLAIMS}). Wait for staff review before claiming another item.",
                            color = Color(0xFF92400E),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp
                        )
                    }
                }
            }
        }
        if (myMatches.isNotEmpty()) {
            item {
                Card(
                    onClick = { vm.switchTab("matches") },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            "${myMatches.size} matching found item(s) detected for your lost report! Tap to view & claim.",
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
        item {
            OutlinedTextField(
                value = state.browseQuery,
                onValueChange = { vm.setBrowseQuery(it) },
                placeholder = { Text("Search by item or place") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(cats) { c ->
                    FilterChip(
                        selected = state.browseFilter == c,
                        onClick = { vm.setBrowseFilter(c) },
                        label = { Text(if (c == "all") "All" else c) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.Inventory2, contentDescription = null, modifier = Modifier.size(38.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        Text("Nothing here yet", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(
                            "No unclaimed items match. File a lost report so our matching engine alerts you automatically.",
                            textAlign = TextAlign.Center,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { item ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(
                                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(catIcon(item.cat), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(item.desc, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text(item.cat, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Default.Place, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(item.loc, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(AppConstants.formatDateTimeDisplay(item.date, item.foundAt), fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        val myClaim = myClaimsByItem[item.id]
                        when {
                            myClaim != null && myClaim.status == "rejected" -> StatusPill("Claim declined — visit office", Color(0xFFFEE2E2), BadRed)
                            myClaim != null -> StatusPill("You claimed this", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
                            item.status == "claimed" -> itemStatusPill("claimed")
                            else -> Button(
                                onClick = { onOpenClaim(item) },
                                enabled = activeClaimCount < AppConstants.MAX_ACTIVE_CLAIMS,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text("This is mine", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StudentMatchesTab(
    state: AppUiState,
    vm: MainViewModel,
    onOpenClaim: (FoundItem) -> Unit
) {
    val openLost = remember(state.myLostReports) { state.myLostReports.filter { it.status != "resolved" } }
    val unclaimed = remember(state.publicItems) { state.publicItems.filter { it.status == "unclaimed" } }
    val matches = remember(openLost, unclaimed) { CampusMatcher.findMatches(openLost, unclaimed) }
    val mineClaims = remember(state.claims, state.authUser) {
        state.claims.filter { it.studentId == state.authUser?.uid }.map { it.itemId }.toSet()
    }
    var resolveConfirmReport by remember { mutableStateOf<LostReport?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("Your matches", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Items handed in matching your lost reports (75% or higher).", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill("75%+ Engine", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
            }
        }

        if (matches.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(24.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(38.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(8.dp))
                        Text("No matches yet", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("When a matching found item is logged at the office (75%+), it appears here automatically.", textAlign = TextAlign.Center, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            matches.forEach { group ->
                items(group.candidates, key = { "${group.lost.id}_${it.item.id}" }) { cand ->
                    val it = cand.item
                    val claimed = it.id in mineClaims
                    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(HotCoral.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                                    Icon(catIcon(it.cat), contentDescription = null, tint = HotCoral)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(it.desc, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusPill("${cand.percent}% match", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
                                        if (claimed) StatusPill("Claimed", Color(0xFFFEF3C7), WarnAmber)
                                    }
                                }
                            }
                            Text("${it.loc} · ${AppConstants.formatDateTimeDisplay(it.date, it.foundAt)}", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Matched with your lost report: \"${group.lost.desc}\"", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Why: ${CampusMatcher.whyText(cand.flags)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (claimed) {
                                    StatusPill("Claim submitted", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
                                } else {
                                    Button(onClick = { onOpenClaim(it) }, shape = RoundedCornerShape(10.dp)) {
                                        Text("This is mine")
                                    }
                                }
                                if (group.lost.studentId == state.authUser?.uid && group.lost.status != "resolved") {
                                    OutlinedButton(onClick = { resolveConfirmReport = group.lost }, shape = RoundedCornerShape(10.dp)) {
                                        Text("Mark lost resolved", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    resolveConfirmReport?.let { rep ->
        CloseableDialog(
            title = "Mark lost item as resolved?",
            subtitle = "Confirm that you recovered \"${rep.desc}\" or want to close this lost report.",
            onDismiss = { resolveConfirmReport = null }
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { resolveConfirmReport = null }) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    vm.resolveMyLostReport(rep.id)
                    resolveConfirmReport = null
                }) { Text("Mark resolved") }
            }
        }
    }
}

@Composable
fun ReportLostTab(vm: MainViewModel) {
    var cat by remember { mutableStateOf(AppConstants.CATEGORIES.first()) }
    var whenIso by remember { mutableStateOf(AppConstants.nowIsoLocal()) }
    var desc by remember { mutableStateOf("") }
    var pick by remember { mutableStateOf<MapPick?>(null) }
    var err by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Report a lost item", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Text("Tell us what you lost. We compare it automatically with every item handed in.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                DropdownField("Category", cat, AppConstants.CATEGORIES, { cat = it })
                DateTimePickerButton("Date & time lost", whenIso, { whenIso = it })
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Details (colour, brand, stickers, case)") },
                    minLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Where did you lose it? (Optional)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("Leave unpinned if unsure", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(6.dp))
                    CampusMapCanvas(pick = pick, onPick = { pick = it }, onClear = { pick = null }, optionalHint = true)
                }
                if (err.isNotBlank()) {
                    Text(err, color = MaterialTheme.colorScheme.error, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = {
                        if (desc.isBlank()) {
                            err = "Please describe the lost item."
                        } else {
                            err = ""
                            vm.submitLostReport(cat, whenIso, desc, pick)
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Send lost report", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun MyClaimsTab(state: AppUiState, vm: MainViewModel) {
    val clipboard = LocalClipboardManager.current
    val uid = state.authUser?.uid.orEmpty()
    val mine = remember(state.claims, uid) { state.claims.filter { it.studentId == uid }.sortedByDescending { it.ts } }
    val steps = listOf("requested" to "Requested", "approved" to "Approved", "ready" to "Ready", "collected" to "Collected")

    LaunchedEffect(mine) {
        mine.filter { (it.status == "ready" || it.status == "approved") && it.handoverCode.isNullOrBlank() }
            .forEach { vm.ensureHandoverCodeForClaim(it) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("My claims", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Text("Track verification status and retrieve your 6-digit Handover OTP.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (mine.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(24.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(38.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        Text("No claims yet", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("Spot your belonging under Browse found and tap \"This is mine\".", textAlign = TextAlign.Center, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            items(mine, key = { it.id }) { c ->
                val idx = steps.indexOfFirst { it.first == c.status }
                val nowMs = System.currentTimeMillis()
                val isLocked = c.lockedUntil > nowMs
                val lockMins = if (isLocked) maxOf(1L, (c.lockedUntil - nowMs + 59_999L) / 60_000L) else 0L
                val rawCode = c.handoverCode.orEmpty()
                val fmtCode = if (rawCode.length == 6) "${rawCode.substring(0, 3)} ${rawCode.substring(3)}" else "------"

                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                                Icon(catIcon(c.cat), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(c.itemDesc, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text("Requested ${AppConstants.formatDateTimeDisplay(null, c.ts)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            when {
                                c.status == "rejected" -> StatusPill("Not approved", Color(0xFFFEE2E2), BadRed)
                                c.status == "in_person" -> StatusPill("In-person proof", Color(0xFFFEF3C7), WarnAmber)
                                c.status == "collected" -> StatusPill("Collected", Color(0xFFDCFCE7), GoodGreen)
                                isLocked -> StatusPill("Locked (${lockMins}m)", Color(0xFFFEE2E2), BadRed)
                            }
                        }

                        if (c.status == "rejected") {
                            Text(
                                "${c.rejectReason.ifBlank { "The verification answers did not match." }} Visit the admin office with your College ID card.",
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else if (c.status == "in_person") {
                            Surface(color = Color(0xFFFEF3C7), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    "In-Person Verification Needed: Multiple or close claims were received. Bring your College ID and physical proof (e.g. device unlock / serial / bill) to the admin office.",
                                    color = Color(0xFF92400E),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                steps.forEachIndexed { k, (_, label) ->
                                    val done = k <= idx
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(if (done) GoodGreen else MaterialTheme.colorScheme.surfaceVariant),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (done) Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(label, fontSize = 11.sp, fontWeight = if (done) FontWeight.Bold else FontWeight.Normal)
                                    }
                                }
                            }

                            if (c.status == "ready") {
                                if (isLocked) {
                                    Surface(color = Color(0xFFFEE2E2), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            "Security Alert: 3 incorrect OTP attempts entered. Locked for $lockMins more minute(s).",
                                            color = BadRed,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp))
                                        .clickable(enabled = rawCode.length == 6) {
                                            clipboard.setText(AnnotatedString(rawCode))
                                        }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            "SECURE HANDOVER OTP CODE",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            fmtCode,
                                            fontSize = 30.sp,
                                            fontWeight = FontWeight.Black,
                                            fontFamily = FontFamily.Monospace,
                                            letterSpacing = 4.sp
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            "Tap code to copy · Present this 6-digit OTP and your College ID card at the admin desk.",
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileTab(
    state: AppUiState,
    vm: MainViewModel,
    onEditProfile: () -> Unit
) {
    val isStaff = state.role != UserRole.STUDENT
    val isManager = state.role == UserRole.MANAGER
    val p = state.profile ?: UserProfile(
        uid = state.authUser?.uid.orEmpty(),
        name = state.adminName.ifBlank { state.authUser?.name ?: "User" },
        email = state.authUser?.email.orEmpty(),
        roll = if (isManager) "Manager" else if (isStaff) "Staff Admin" else "",
        dept = if (isManager) "Administration (Manager)" else if (isStaff) "Campus Administration" else ""
    )
    var resolveReportConfirm by remember { mutableStateOf<LostReport?>(null) }

    val gotBack = remember(state.claims, state.authUser) {
        state.claims.filter { it.studentId == state.authUser?.uid && it.status == "collected" }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (isStaff) "Staff Profile" else "Your profile", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        if (isStaff) "Signed in as ${p.name} (${if (isManager) "Primary Manager" else "Staff Admin"})." else "Only you and the admin office can see this.",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(onClick = onEditProfile, shape = RoundedCornerShape(12.dp)) {
                    Text(if (isManager) "Edit" else if (isStaff) "Edit" else "Edit details", fontSize = 13.sp)
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        AvatarCircle(name = p.name, photoDataUri = p.photo, size = 60.dp)
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(p.name, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                if (isStaff) {
                                    StatusPill(
                                        if (isManager) "Primary Manager" else "Staff Admin",
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Text(
                                "${p.roll}${if (p.dept.isNotBlank()) " · ${p.dept}" else ""}${if (p.year.isNotBlank()) " · ${p.year}" else ""}",
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text("${p.email}  ·  ${p.phone.ifBlank { "No phone added" }}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        when {
                            isManager -> "Manager rights: You can edit all profile fields, Gmail, and profile photos."
                            isStaff -> "Staff role: You can edit name, department, and phone. Gmail is managed by the manager."
                            else -> "Name, roll number, department, Gmail, and profile photo are verified college records (Manager-only). You can update contact phone and year of study."
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Notification Toggle Card
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text("Device Notifications & Alerts", fontWeight = FontWeight.Bold, fontSize = 15.5.sp)
                            Text("Push alerts, match alerts, OTP updates & banners", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = state.notifsEnabled, onCheckedChange = { vm.toggleNotifsEnabled(it) })
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text("Instant Live Alerts (When Closed)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Keeps live Supabase Realtime connected in background", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = state.instantRealtimeEnabled && state.notifsEnabled,
                            enabled = state.notifsEnabled,
                            onCheckedChange = { vm.toggleInstantRealtime(it) }
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            when {
                                !state.notifsEnabled -> "○ Alerts Muted"
                                state.instantRealtimeEnabled -> "● Live Instant Alerts Active"
                                else -> "● Battery Saver (15m checks)"
                            },
                            color = if (state.notifsEnabled) GoodGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp
                        )
                        OutlinedButton(onClick = { vm.sendTestNotification() }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                            Text("Send test notification", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        if (!isStaff) {
            // Student History Card (Note: No "found items returned" count per user spec; includes student-only "Mark resolved"!)
            item {
                Text("Your history", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.weight(1f)) {
                        Column(Modifier.padding(14.dp)) {
                            Text("${state.myLostReports.size}", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = HotCoral)
                            Text("Lost reports filed", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.weight(1f)) {
                        Column(Modifier.padding(14.dp)) {
                            Text("${gotBack.size}", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = InfoBlue)
                            Text("Own items got back", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            if (state.myLostReports.isEmpty() && gotBack.isEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Nothing yet. Lost reports you file and items you recover will appear here.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(state.myLostReports, key = { it.id }) { rep ->
                    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("${rep.cat}: ${rep.desc}", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                                Text(
                                    "${AppConstants.formatDateTimeDisplay(rep.whenStr, rep.ts)} · ${rep.zone}",
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (rep.status == "resolved") {
                                StatusPill("Resolved", Color(0xFFDCFCE7), GoodGreen)
                            } else {
                                OutlinedButton(
                                    onClick = { resolveReportConfirm = rep },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("Mark resolved", fontSize = 11.5.sp)
                                }
                            }
                        }
                    }
                }
                items(gotBack, key = { it.id }) { g ->
                    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(g.itemDesc, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                                Text(AppConstants.formatDateTimeDisplay(null, g.ts), fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusPill("Got back", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        } else {
            val myLogged = state.privItems.count { it.loggedBy == state.adminName }
            val myHandovers = state.handovers.count { it.by == state.adminName }
            item {
                Text("Staff Activity & Overview", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.weight(1f)) {
                        Column(Modifier.padding(14.dp)) {
                            Text("$myLogged", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = BrandTeal)
                            Text("Logged by you", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.weight(1f)) {
                        Column(Modifier.padding(14.dp)) {
                            Text("$myHandovers", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = GoodGreen)
                            Text("Handovers", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.weight(1f)) {
                        Column(Modifier.padding(14.dp)) {
                            Text("${state.privItems.size}", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = InfoBlue)
                            Text("Campus total", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    resolveReportConfirm?.let { rep ->
        CloseableDialog(
            title = "Mark lost item as resolved?",
            subtitle = "Confirm that you found \"${rep.desc}\" or want to close this lost report.",
            onDismiss = { resolveReportConfirm = null }
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { resolveReportConfirm = null }) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    vm.resolveMyLostReport(rep.id)
                    resolveReportConfirm = null
                }) { Text("Mark resolved") }
            }
        }
    }
}
