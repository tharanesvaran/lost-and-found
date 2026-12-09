package com.college.lostandfound

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.max

@Composable
fun AdminDashboardTab(state: AppUiState, vm: MainViewModel) {
    val openLost = remember(state.lostReports) { state.lostReports.filter { it.status != "resolved" } }
    val unclaimed = remember(state.privItems) { state.privItems.filter { it.status == "unclaimed" } }
    val matchCount = remember(openLost, unclaimed) { CampusMatcher.findMatches(openLost, unclaimed).size }
    val pendingClaims = remember(state.claims) { state.claims.count { it.status == "requested" } }

    val q = state.dashQuery.lowercase().trim()
    val filteredLost = remember(state.lostReports, state.dashFilter, q) {
        state.lostReports.filter { l ->
            when (state.dashFilter) {
                "lost" -> true
                "all" -> l.status != "resolved"
                else -> false
            } && (q.isEmpty() || "${l.desc} ${l.name} ${l.roll} ${l.cat} ${l.zone}".lowercase().contains(q))
        }
    }
    val filteredItems = remember(state.privItems, state.dashFilter, q) {
        state.privItems.filter { i ->
            (state.dashFilter == "all" || state.dashFilter == i.status) && state.dashFilter != "lost" &&
                (q.isEmpty() || "${i.desc} ${i.cat} ${i.loc} ${i.finder} ${i.storage}".lowercase().contains(q))
        }
    }
    var deleteConfirmItem by remember { mutableStateOf<FoundItem?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Dashboard", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Signed in as ${state.adminName} (${if (state.role == UserRole.MANAGER) "Manager" else "Admin"})", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(onClick = { vm.switchTab("add") }, shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add item")
                }
            }
        }

        // Quick stats
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StatTile("Unclaimed", unclaimed.size, InfoBlue, Modifier.weight(1f)) { vm.setDashFilter("unclaimed") }
                StatTile("Lost Reports", openLost.size, HotCoral, Modifier.weight(1f)) { vm.setDashFilter("lost") }
                StatTile("Matches", matchCount, BrandTeal, Modifier.weight(1f)) { vm.switchTab("matches") }
                StatTile("Claims", pendingClaims, WarnAmber, Modifier.weight(1f)) { vm.switchTab("claims") }
            }
        }

        item {
            OutlinedTextField(
                value = state.dashQuery,
                onValueChange = { vm.setDashQuery(it) },
                placeholder = { Text("Search items, lost reports, students, shelves") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            val filters = listOf(
                "all" to "All",
                "unclaimed" to "Unclaimed",
                "lost" to "Lost (${openLost.size})",
                "claimed" to "Claimed",
                "returned" to "Returned",
                "expired" to "Expired"
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filters) { (key, label) ->
                    FilterChip(
                        selected = state.dashFilter == key,
                        onClick = { vm.setDashFilter(key) },
                        label = { Text(label) }
                    )
                }
            }
        }

        if (filteredLost.isNotEmpty()) {
            item { Text("Student Lost Reports (${filteredLost.size})", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
            items(filteredLost, key = { "lost_${it.id}" }) { l ->
                val stuProf = state.profiles.firstOrNull { it.uid == l.studentId }
                val sName = l.name.ifBlank { stuProf?.name ?: "Student" }
                val sRoll = l.roll.ifBlank { stuProf?.roll.orEmpty() }
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AvatarCircle(name = sName, photoDataUri = stuProf?.photo, size = 44.dp, bgColor = HotCoral.copy(alpha = 0.18f), contentColor = HotCoral)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(l.desc, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, modifier = Modifier.weight(1f))
                                StatusPill(
                                    if (l.status == "resolved") "Resolved" else "Lost Report",
                                    if (l.status == "resolved") Color(0xFFDCFCE7) else Color(0xFFFEE2E2),
                                    if (l.status == "resolved") GoodGreen else BadRed
                                )
                            }
                            Text("$sName${if (sRoll.isNotBlank()) " ($sRoll)" else ""} · ${l.cat}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${l.zone} · Lost: ${AppConstants.formatDateTimeDisplay(l.whenStr, if (l.whenTs > 0) l.whenTs else l.ts)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (l.status != "resolved") {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("Only the posting student can mark resolved", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (filteredItems.isNotEmpty()) {
            item { Text("Found Items in Storage (${filteredItems.size})", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
            items(filteredItems, key = { "found_${it.id}" }) { item ->
                val daysLeft = max(0, ceil((item.expiresAt - System.currentTimeMillis()).toDouble() / AppConstants.DAY_MS).toInt())
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(item.desc, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            itemStatusPill(item.status)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (item.locked) StatusPill("Locked cabinet", HotCoral.copy(alpha = 0.14f), HotCoral)
                            if (item.sensitive) StatusPill("Not public", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                            if (item.status != "returned") StatusPill("${daysLeft}d left", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
                        }
                        Text("${item.cat} · ${item.loc} · ${item.storage.ifBlank { "No shelf" }}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Found: ${AppConstants.formatDateTimeDisplay(item.date, item.foundAt)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (item.privateNote.isNotBlank()) {
                            Text("Private: ${item.privateNote}", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                        }
                        if (item.status == "expired") {
                            DropdownField(
                                label = "Disposition outcome",
                                value = item.disposition.ifBlank { "Choose outcome" },
                                options = AppConstants.DISPOSITIONS,
                                onSelect = { vm.updateItemField(item, disposition = it) }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (item.status == "unclaimed" && item.sensitive) {
                                Button(onClick = { vm.updateItemField(item, status = "returned") }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                                    Text("Mark returned", fontSize = 12.sp)
                                }
                            }
                            OutlinedButton(onClick = { deleteConfirmItem = item }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                                Text("Remove", fontSize = 12.sp, color = BadRed)
                            }
                        }
                    }
                }
            }
        }
    }

    deleteConfirmItem?.let { target ->
        CloseableDialog(title = "Remove found item?", subtitle = "Delete \"${target.desc}\" from inventory?", onDismiss = { deleteConfirmItem = null }) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { deleteConfirmItem = null }) { Text("Cancel") }
                Button(
                    onClick = {
                        vm.deleteFoundItem(target.id)
                        deleteConfirmItem = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BadRed)
                ) { Text("Remove") }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, count: Int, accent: Color, modifier: Modifier, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
    ) {
        Column(Modifier.padding(10.dp)) {
            Text("$count", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = accent)
            Text(label, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
fun AddFoundItemTab(state: AppUiState, vm: MainViewModel) {
    var cat by remember { mutableStateOf(AppConstants.CATEGORIES.first()) }
    var dateIso by remember { mutableStateOf(AppConstants.nowIsoLocal()) }
    var desc by remember { mutableStateOf("") }
    var privNote by remember { mutableStateOf("") }
    var loc by remember { mutableStateOf("Block A") }
    var finderText by remember { mutableStateOf("") }
    var pick by remember { mutableStateOf<MapPick?>(null) }
    val isValuable = cat in AppConstants.VALUABLES || cat in AppConstants.SENSITIVE
    val isSensitive = cat in AppConstants.SENSITIVE
    var locked by remember(cat) { mutableStateOf(isValuable) }
    var storage by remember(cat, state.privItems.size) {
        val nextNum = if (isValuable) state.privItems.count { it.locked } + 1 else state.privItems.count { !it.locked } + 1
        mutableStateOf(if (isValuable) "Cabinet L-$nextNum" else "Shelf A-$nextNum")
    }
    var q1 by remember { mutableStateOf("What is on the lock screen or wallpaper?") }
    var a1 by remember { mutableStateOf("") }
    var q2 by remember { mutableStateOf("") }
    var a2 by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Add found item", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Text("Log everything handed in to the office.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DropdownField("Category", cat, AppConstants.CATEGORIES, { cat = it })
                DateTimePickerButton("Date & time found", dateIso, { dateIso = it })
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Public description (shown to students)") }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = privNote, onValueChange = { privNote = it }, label = { Text("Private details (staff only)") }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                DropdownField("Location found", loc, AppConstants.ZONES.map { it.name } + "Campus grounds", { selected ->
                    loc = selected
                    AppConstants.ZONES.firstOrNull { it.name == selected }?.let { z ->
                        pick = MapPick(z.x + z.w / 2, z.y + z.h / 2, z.name)
                    }
                })
                CampusMapCanvas(
                    pick = pick,
                    onPick = { p -> pick = p; loc = p.zone },
                    onClear = { pick = null },
                    optionalHint = false
                )
                OutlinedTextField(value = finderText, onValueChange = { finderText = it }, label = { Text("Found by (optional: Name (RollNo))") }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = storage, onValueChange = { storage = it }, label = { Text("Storage number (Shelf / Cabinet)") }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = locked, onCheckedChange = { locked = it })
                    Text("Locked cabinet (valuables)", fontSize = 13.5.sp)
                }
                if (isSensitive) {
                    Surface(color = Color(0xFFFEF3C7), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Text("Sensitive items (ID/ATM/Certificate) stay private. Contact the student directly.", color = WarnAmber, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
                    }
                } else {
                    OutlinedTextField(value = q1, onValueChange = { q1 = it }, label = { Text("Ownership question 1") }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = a1, onValueChange = { a1 = it }, label = { Text("Answer 1") }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = q2, onValueChange = { q2 = it }, label = { Text("Ownership question 2 (optional)") }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = a2, onValueChange = { a2 = it }, label = { Text("Answer 2") }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                }
                if (err.isNotBlank()) Text(err, color = MaterialTheme.colorScheme.error, fontSize = 12.5.sp)
                Button(
                    onClick = {
                        if (desc.isBlank() || storage.isBlank()) {
                            err = "Public description and storage number are required."
                        } else {
                            err = ""
                            vm.addFoundItem(cat, dateIso, desc, privNote, loc, finderText, storage, locked, q1, a1, q2, a2, pick)
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Save item", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun AdminClaimsTab(
    state: AppUiState,
    vm: MainViewModel,
    onOpenHandover: (ClaimItem) -> Unit
) {
    val ctx = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Claims", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Text("Compare competing claims side-by-side, verify identity, or decline before handover.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (state.claims.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                    Text("No claims yet. Claims appear here when students tap \"This is mine\".", modifier = Modifier.padding(20.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            val grouped = state.claims.groupBy { it.itemId }.entries.toList()
            items(grouped, key = { it.key }) { (itemId, groupClaims) ->
                val it = state.privItems.firstOrNull { i -> i.id == itemId }
                val first = groupClaims.first()
                val competingCount = groupClaims.count { it.status != "rejected" }
                val hasWinner = groupClaims.any { it.status in setOf("approved", "ready", "collected") }

                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(first.itemDesc, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text("${it?.storage.orEmpty().ifBlank { "Admin Office" }} · ${groupClaims.size} claim(s)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (competingCount > 1) {
                                StatusPill("⚠ $competingCount competing", Color(0xFFFEE2E2), BadRed)
                            }
                        }

                        groupClaims.forEach { c ->
                            val claimant = state.profiles.firstOrNull { it.uid == c.studentId }
                            val ans = state.claimAnswers[c.studentId]?.get(c.id) ?: ClaimAnswer()
                            val m1 = ans.a1.isNotBlank() && it?.a1?.isNotBlank() == true && ans.a1.trim().equals(it.a1.trim(), ignoreCase = true)
                            val hasPriorLost = state.lostReports.any { l -> l.studentId == c.studentId }
                            val nowMs = System.currentTimeMillis()
                            val isLocked = c.lockedUntil > nowMs
                            val lockMins = if (isLocked) maxOf(1L, (c.lockedUntil - nowMs + 59_999L) / 60_000L) else 0L
                            val otherWon = hasWinner && c.status !in setOf("approved", "ready", "collected")
                            val canDecline = c.status in setOf("requested", "in_person", "approved", "ready")

                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        AvatarCircle(name = claimant?.name ?: "Student", photoDataUri = claimant?.photo, size = 40.dp)
                                        Column(Modifier.weight(1f)) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Text(claimant?.name ?: "Student", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                                if (hasPriorLost) StatusPill("Prior Lost Report", Color(0xFFDCFCE7), GoodGreen)
                                            }
                                            Text(
                                                "${claimant?.roll ?: "No roll"}${claimant?.dept?.takeIf { d -> d.isNotBlank() }?.let { d -> " · $d" } ?: ""} · ${AppConstants.formatDateTimeDisplay(null, c.ts)}",
                                                fontSize = 11.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (isLocked) StatusPill("Locked (${lockMins}m)", Color(0xFFFEE2E2), BadRed)
                                            StatusPill(
                                                when (c.status) {
                                                    "ready" -> "ready (OTP)"
                                                    "in_person" -> "in-person proof"
                                                    else -> c.status
                                                },
                                                when (c.status) {
                                                    "rejected" -> Color(0xFFFEE2E2)
                                                    "collected" -> Color(0xFFDCFCE7)
                                                    else -> MaterialTheme.colorScheme.primaryContainer
                                                },
                                                when (c.status) {
                                                    "rejected" -> BadRed
                                                    "collected" -> GoodGreen
                                                    else -> MaterialTheme.colorScheme.primary
                                                }
                                            )
                                        }
                                    }

                                    if (c.status in setOf("requested", "in_person", "approved", "ready") && it != null) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)).padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text("Q1: ${it.q1.ifBlank { "Question 1" }}", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text("Student: ${ans.a1}  |  Recorded: ${it.a1.ifBlank { "none" }} ${if (m1) "(Matches)" else ""}", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, color = if (m1) GoodGreen else MaterialTheme.colorScheme.onSurface)
                                            if (it.q2.isNotBlank()) {
                                                Text("Q2: ${it.q2}", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text("Student: ${ans.a2}  |  Recorded: ${it.a2.ifBlank { "none" }}", fontSize = 12.5.sp)
                                            }
                                        }
                                    }

                                    if (c.status == "rejected" && c.rejectReason.isNotBlank()) {
                                        Text("Reason: ${c.rejectReason}", fontSize = 11.5.sp, color = BadRed)
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        when (c.status) {
                                            "requested" -> {
                                                Button(onClick = { vm.updateClaimStatus(c, "approved") }, enabled = !otherWon) { Text("Approve") }
                                                OutlinedButton(onClick = { vm.updateClaimStatus(c, "in_person") }, enabled = !otherWon) { Text("In-Person") }
                                            }
                                            "in_person" -> {
                                                Button(onClick = { vm.updateClaimStatus(c, "approved") }, enabled = !otherWon) { Text("Approve") }
                                            }
                                            "approved" -> {
                                                Button(onClick = { vm.updateClaimStatus(c, "ready") }) { Text("Mark ready") }
                                            }
                                            "ready" -> {
                                                Button(onClick = { onOpenHandover(c) }) {
                                                    Text(if (isLocked) "Locked - View" else "Handover")
                                                }
                                            }
                                        }
                                        if (canDecline) {
                                            OutlinedButton(
                                                onClick = { vm.updateClaimStatus(c, "rejected") },
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = BadRed)
                                            ) { Text("Decline") }
                                        }
                                        val stuPhone = claimant?.phone.orEmpty()
                                        if (stuPhone.isNotBlank()) {
                                            OutlinedButton(
                                                onClick = {
                                                    val msg = when (c.status) {
                                                        "ready" -> {
                                                            val otpTxt = c.handoverCode?.takeIf { code -> code.length == 6 }
                                                                ?.let { code -> " (Code: ${code.substring(0, 3)} ${code.substring(3)})" } ?: ""
                                                            "Lost & Found: Hi ${claimant?.name ?: "Student"}, your claim for \"${c.itemDesc}\" is ready for pickup at the Admin Office$otpTxt. Bring your College ID."
                                                        }
                                                        "in_person" -> "Lost & Found: Hi ${claimant?.name ?: "Student"}, please visit the Admin Office with your College ID and physical proof to verify \"${c.itemDesc}\"."
                                                        "approved" -> "Lost & Found: Hi ${claimant?.name ?: "Student"}, your claim for \"${c.itemDesc}\" is approved. Wait for pickup confirmation."
                                                        else -> "Lost & Found: Hi ${claimant?.name ?: "Student"}, update regarding your claim for \"${c.itemDesc}\"."
                                                    }
                                                    launchSmsComposer(ctx, stuPhone, msg)
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                            ) {
                                                Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("SMS", fontSize = 12.sp)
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
    }
}

@Composable
fun AdminMatchesTab(state: AppUiState) {
    val ctx = LocalContext.current
    val openLost = remember(state.lostReports) { state.lostReports.filter { it.status != "resolved" } }
    val unclaimed = remember(state.privItems) { state.privItems.filter { it.status == "unclaimed" } }
    val matches = remember(openLost, unclaimed) { CampusMatcher.findMatches(openLost, unclaimed) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Matches", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                    Text("75%+ matches between lost reports and stored items.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill("C Engine", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
            }
        }
        if (matches.isEmpty()) {
            item {
                Text("No matches of 75% or higher right now.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.5.sp)
            }
        } else {
            items(matches, key = { it.lost.id }) { grp ->
                val best = grp.candidates.first()
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("${grp.lost.name.ifBlank { "Student" }} lost: ${grp.lost.desc}", fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            StatusPill("${best.percent}% match", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
                        }
                        Text("Best found item: ${best.item.desc} (${best.item.storage.ifBlank { "Office" }})", fontSize = 13.sp)
                        Text("Why: ${CampusMatcher.whyText(best.flags)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Only the student who posted this lost report can mark it resolved.", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val stuPhone = grp.lost.phone.ifBlank {
                            state.profiles.firstOrNull { it.uid == grp.lost.studentId }?.phone.orEmpty()
                        }
                        if (stuPhone.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    val stuName = grp.lost.name.ifBlank { "Student" }
                                    val msg = "Lost & Found: Hi $stuName, a ${best.percent}% match (\"${best.item.desc}\") was found for your lost \"${grp.lost.desc}\". Open the app to claim it."
                                    launchSmsComposer(ctx, stuPhone, msg)
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Notify via SMS", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StudentsDirectoryTab(
    state: AppUiState,
    vm: MainViewModel,
    onEditStudent: (UserProfile) -> Unit
) {
    val ctx = LocalContext.current
    val isManager = state.role == UserRole.MANAGER
    val q = state.studentsQuery.lowercase().trim()
    val list = remember(state.profiles, q) {
        state.profiles.filter { p ->
            q.isEmpty() || "${p.name} ${p.roll} ${p.dept} ${p.email} ${p.phone}".lowercase().contains(q)
        }
    }
    var deleteConfirm by remember { mutableStateOf<UserProfile?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Students", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                if (isManager) "Search, update details, and manage student profile photos." else "Search students and update verified details (Manager edits photos & Gmail).",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = state.studentsQuery,
                onValueChange = { vm.setStudentsQuery(it) },
                placeholder = { Text("Search name, roll, phone, email, dept...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        items(list, key = { it.uid }) { p ->
            val targetIsMgr = vm.isManagerTarget(p)
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                    AvatarCircle(name = p.name, photoDataUri = p.photo, size = 48.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(p.name, fontWeight = FontWeight.Bold, fontSize = 15.5.sp)
                        Text("${p.roll}${if (p.dept.isNotBlank()) " · ${p.dept}" else ""}${if (p.year.isNotBlank()) " · ${p.year}" else ""}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${p.email}${if (p.phone.isNotBlank()) " · ${p.phone}" else ""}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (p.phone.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        launchSmsComposer(ctx, p.phone, "Lost & Found (Admin Office): Hi ${p.name}, ")
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("SMS", fontSize = 11.5.sp)
                                }
                            }
                            if (isManager) {
                                OutlinedButton(onClick = { onEditStudent(p) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)) {
                                    Text("Edit / Photo", fontSize = 11.5.sp)
                                }
                                if (!targetIsMgr) {
                                    OutlinedButton(onClick = { deleteConfirm = p }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)) {
                                        Text("Remove", fontSize = 11.5.sp, color = BadRed)
                                    }
                                }
                            } else {
                                if (targetIsMgr) {
                                    StatusPill("Manager (Protected)", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
                                } else {
                                    OutlinedButton(onClick = { onEditStudent(p) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)) {
                                        Text("Edit student", fontSize = 11.5.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    deleteConfirm?.let { stu ->
        CloseableDialog(title = "Remove student?", subtitle = "Remove ${stu.name} (${stu.roll}) from student registry?", onDismiss = { deleteConfirm = null }) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { deleteConfirm = null }) { Text("Cancel") }
                Button(
                    onClick = {
                        vm.deleteStudentProfile(stu)
                        deleteConfirm = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BadRed)
                ) { Text("Confirm remove") }
            }
        }
    }
}

@Composable
fun AdminsManageTab(state: AppUiState, vm: MainViewModel) {
    var editingAdmin by remember { mutableStateOf<AdminAllowEntry?>(null) }
    var isAddingNew by remember { mutableStateOf(false) }

    if (state.role != UserRole.MANAGER) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Only Managers can manage staff roles.")
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Manage Staff", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Add, edit roles, or remove Admin & Manager access.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(onClick = {
                    editingAdmin = AdminAllowEntry("", "", "admin")
                    isAddingNew = true
                }, shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(" Add")
                }
            }
        }
        items(state.allowlist, key = { it.email }) { adm ->
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AvatarCircle(name = adm.username.ifBlank { adm.email }, photoDataUri = null, size = 44.dp)
                    Column(Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(adm.username.ifBlank { adm.email }, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            StatusPill(if (adm.role == "manager") "Manager" else "Admin", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
                        }
                        Text(adm.email, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (!adm.isPrimary) {
                        Column(horizontalAlignment = Alignment.End) {
                            TextButton(onClick = { editingAdmin = adm; isAddingNew = false }) { Text("Edit", fontSize = 12.sp) }
                            if (adm.email != state.authUser?.email?.lowercase()) {
                                TextButton(onClick = { vm.deleteStaffMember(adm.email) }) { Text("Remove", color = BadRed, fontSize = 12.sp) }
                            }
                        }
                    }
                }
            }
        }
    }

    editingAdmin?.let { existing ->
        var email by remember { mutableStateOf(existing.email) }
        var username by remember { mutableStateOf(existing.username) }
        var role by remember { mutableStateOf(existing.role) }
        CloseableDialog(
            title = if (isAddingNew) "Add staff member" else "Edit staff member",
            subtitle = "Staff Google account email & portal permission level.",
            onDismiss = { editingAdmin = null }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Google email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Display Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                DropdownField("Role", role, listOf("admin", "manager"), { role = it })
                Button(
                    onClick = {
                        vm.saveStaffMember(if (isAddingNew) null else existing.email, email, username, role)
                        editingAdmin = null
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isAddingNew) "Add staff" else "Save changes")
                }
            }
        }
    }
}

@Composable
fun AdminToolsTab(state: AppUiState, vm: MainViewModel) {
    var sliderDays by remember(state.holdDays) { mutableFloatStateOf(state.holdDays.toFloat()) }
    val byCat = remember(state.privItems) {
        state.privItems.groupingBy { it.cat }.eachCount().entries.sortedByDescending { it.value }
    }
    val maxCount = max(1, byCat.maxOfOrNull { it.value } ?: 1)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Reports & Settings", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                    Text("CSV audit export, handover log & holding period.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(onClick = { vm.exportMonthlyCsv() }, shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("CSV")
                }
            }
        }

        item {
            CampusLossHeatmapCard(lostReports = state.lostReports, privItems = state.privItems)
        }

        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Most Lost Categories", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    if (byCat.isEmpty()) {
                        Text("No item data yet.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        byCat.forEach { (catName, cnt) ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(catName, fontSize = 12.sp, modifier = Modifier.width(105.dp))
                                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                                    Box(Modifier.fillMaxWidth(cnt.toFloat() / maxCount).fillMaxHeight().background(BrandTeal))
                                }
                                Text("$cnt", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Holding Period: ${sliderDays.toInt()} days", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Slider(value = sliderDays, onValueChange = { sliderDays = it }, valueRange = 30f..60f, steps = 29)
                    Button(onClick = { vm.saveHoldDays(sliderDays.toInt()) }, shape = RoundedCornerShape(10.dp)) {
                        Text("Save holding period")
                    }
                }
            }
        }

        item {
            Text("Handover Log (${state.handovers.size})", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        }
        if (state.handovers.isEmpty()) {
            item { Text("No handovers recorded yet.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(state.handovers, key = { it.id }) { h ->
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(h.itemDesc, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("${h.studentName} (${h.roll}) · By ${h.by}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(AppConstants.formatDateTimeDisplay(null, h.at), fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusPill("OTP verified", Color(0xFFDCFCE7), GoodGreen)
                    }
                }
            }
        }
    }
}

private fun launchSmsComposer(ctx: Context, phone: String, message: String) {
    val (ok, err) = MediaUtils.openSmsComposer(ctx, phone, message)
    if (!ok) {
        Toast.makeText(ctx, err, Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun AdminSmsTab(state: AppUiState) {
    val ctx = LocalContext.current
    var search by remember { mutableStateOf("") }
    var selectedStudent by remember { mutableStateOf<UserProfile?>(null) }
    var phoneInput by remember { mutableStateOf("") }
    var selectedTemplate by remember { mutableStateOf("pickup") }
    var messageInput by remember {
        mutableStateOf("Lost & Found: Please visit the Admin Office with your College ID regarding your item.")
    }

    val filteredStudents = remember(state.profiles, search) {
        val q = search.lowercase().trim()
        state.profiles.filter { p ->
            q.isEmpty() || "${p.name} ${p.roll} ${p.phone} ${p.dept}".lowercase().contains(q)
        }
    }

    fun applyTemplate(tpl: String, stu: UserProfile?) {
        selectedTemplate = tpl
        val name = stu?.name?.ifBlank { "Student" } ?: "Student"
        val readyClaim = stu?.let { s ->
            state.claims.firstOrNull { it.studentId == s.uid && it.status == "ready" }
        }
        val activeClaim = stu?.let { s ->
            state.claims.firstOrNull { it.studentId == s.uid && it.status in setOf("requested", "in_person", "approved", "ready") }
        }
        messageInput = when (tpl) {
            "pickup" -> {
                val itemTxt = readyClaim?.itemDesc ?: activeClaim?.itemDesc ?: "your claimed item"
                val codeTxt = readyClaim?.handoverCode?.takeIf { it.length == 6 }
                    ?.let { " (Code: ${it.substring(0, 3)} ${it.substring(3)})" } ?: ""
                "Lost & Found: Hi $name, \"$itemTxt\" is ready for pickup at the Admin Office$codeTxt. Please bring your College ID."
            }
            "sensitive" -> "Lost & Found: Hi $name, a sensitive document (ID card / ATM card / Certificate) matching your details is at the Admin Office. Bring your College ID to collect it."
            "match" -> "Lost & Found: Hi $name, an item matching your lost report has been found! Open the Lost & Found app to review and submit a claim."
            "in_person" -> "Lost & Found: Hi $name, please visit the Admin Office with your College ID and physical proof to verify ownership of your claimed item."
            else -> "Lost & Found: Hi $name, "
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Send SMS Alert", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                "Pick a student and template to open your SMS app pre-filled and ready to send.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("1. Recipient", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = { phoneInput = it },
                        label = { Text("Student phone number") },
                        placeholder = { Text("Select student below or enter number") },
                        leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("2. Quick Message Template", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val templates = listOf(
                            "pickup" to "Ready + OTP",
                            "sensitive" to "Sensitive Item",
                            "match" to "Match Alert",
                            "in_person" to "In-Person Proof",
                            "custom" to "Custom"
                        )
                        items(templates) { (key, label) ->
                            FilterChip(
                                selected = selectedTemplate == key,
                                onClick = { applyTemplate(key, selectedStudent) },
                                label = { Text(label, fontSize = 12.sp) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = messageInput,
                        onValueChange = { messageInput = it },
                        label = { Text("SMS Message") },
                        minLines = 3,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = { launchSmsComposer(ctx, phoneInput, messageInput) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open SMS App (Ready to Send)", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Text("Quick-Pick Student (${filteredStudents.size})", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search student by name, roll, or phone...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        items(filteredStudents, key = { it.uid }) { stu ->
            val isSelected = selectedStudent?.uid == stu.uid
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier.fillMaxWidth().clickable {
                    selectedStudent = stu
                    phoneInput = stu.phone
                    applyTemplate(selectedTemplate, stu)
                    if (stu.phone.isBlank()) {
                        Toast.makeText(ctx, "${stu.name} has no phone number saved yet.", Toast.LENGTH_SHORT).show()
                    }
                }
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AvatarCircle(name = stu.name, photoDataUri = stu.photo, size = 38.dp)
                    Column(Modifier.weight(1f)) {
                        Text(stu.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            "${stu.roll.ifBlank { "No roll" }} · ${stu.phone.ifBlank { "No phone saved" }}",
                            fontSize = 12.sp,
                            color = if (stu.phone.isBlank()) BadRed else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isSelected) {
                        StatusPill("Selected", BrandTeal.copy(alpha = 0.15f), BrandTeal)
                    }
                }
            }
        }
    }
}

@Composable
fun AdminBroadcastTab(state: AppUiState, vm: MainViewModel) {
    var title by remember { mutableStateOf("Campus Notice") }
    var body by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Broadcast Notice", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                "Send any instruction or announcement directly as an instant notification to all students.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Notice title") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("Instruction / Message for students") },
                        placeholder = { Text("e.g. Cultural Fest lost items are held at Block A desk until Friday 4 PM.") },
                        minLines = 3,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (body.isNotBlank()) {
                                vm.sendBroadcastNotice(title, body)
                                body = ""
                            } else {
                                vm.sendBroadcastNotice(title, body)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Send Broadcast to All Students", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Text("Recent Sent Broadcasts (${state.broadcasts.size})", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        if (state.broadcasts.isEmpty()) {
            item {
                Text("No campus notices sent yet.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(state.broadcasts, key = { it.id }) { b ->
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(b.title.ifBlank { "Campus Notice" }, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, modifier = Modifier.weight(1f))
                            Text(AppConstants.formatDateTimeDisplay(null, b.at), fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(b.body, fontSize = 13.sp)
                        if (b.by.isNotBlank()) {
                            Text("Sent by ${b.by}", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
