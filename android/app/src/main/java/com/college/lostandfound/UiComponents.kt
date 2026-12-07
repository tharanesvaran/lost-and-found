package com.college.lostandfound

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.util.Calendar
import kotlin.math.max
import kotlin.math.roundToInt

val BrandTeal = Color(0xFF0B9A89)
val BrandDark = Color(0xFF087A6C)
val HotCoral = Color(0xFFFF6A4D)
val GoodGreen = Color(0xFF16A34A)
val WarnAmber = Color(0xFFD97706)
val BadRed = Color(0xFFDC2626)
val InfoBlue = Color(0xFF2563EB)

private val LightColors = lightColorScheme(
    primary = BrandTeal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD8F3EE),
    onPrimaryContainer = Color(0xFF064E45),
    secondary = HotCoral,
    onSecondary = Color.White,
    background = Color(0xFFEAF3F0),
    onBackground = Color(0xFF0E1F1C),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0E1F1C),
    surfaceVariant = Color(0xFFF3F8F6),
    onSurfaceVariant = Color(0xFF587069),
    outline = Color(0xFFD0DFDA),
    error = BadRed
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF2DD4BF),
    onPrimary = Color(0xFF042F2E),
    primaryContainer = Color(0xFF115E59),
    onPrimaryContainer = Color(0xFFCCFBF1),
    secondary = HotCoral,
    onSecondary = Color.White,
    background = Color(0xFF0B1413),
    onBackground = Color(0xFFEDF6F4),
    surface = Color(0xFF121F1D),
    onSurface = Color(0xFFEDF6F4),
    surfaceVariant = Color(0xFF1A2A27),
    onSurfaceVariant = Color(0xFF9BB2AC),
    outline = Color(0xFF2B403B),
    error = Color(0xFFF87171)
)

@Composable
fun LostFoundTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}

fun catIcon(cat: String): ImageVector = when (cat) {
    "Phone" -> Icons.Default.PhoneAndroid
    "Wallet" -> Icons.Default.AccountBalanceWallet
    "Laptop" -> Icons.Default.Laptop
    "Keys" -> Icons.Default.VpnKey
    "Bag" -> Icons.Default.ShoppingBag
    "Water bottle" -> Icons.Default.LocalDrink
    "Books / notes" -> Icons.Default.MenuBook
    "Earphones" -> Icons.Default.Headphones
    "Watch / jewellery" -> Icons.Default.Watch
    "Clothing" -> Icons.Default.Checkroom
    "ID card" -> Icons.Default.Badge
    "ATM card" -> Icons.Default.CreditCard
    "Certificate" -> Icons.Default.Description
    else -> Icons.Default.Inventory2
}

@Composable
fun AvatarCircle(
    name: String,
    photoDataUri: String?,
    size: Dp = 44.dp,
    bgColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary
) {
    val bmp = remember(photoDataUri) { MediaUtils.decodeDataUriToImageBitmap(photoDataUri) }
    val letter = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = letter,
                color = contentColor,
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size.value * 0.4f).sp
            )
        }
    }
}

@Composable
fun StatusPill(text: String, bg: Color, fg: Color, modifier: Modifier = Modifier) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun itemStatusPill(status: String) {
    val (bg, fg) = when (status) {
        "unclaimed" -> Color(0xFFDBEAFE) to InfoBlue
        "claimed" -> Color(0xFFFEF3C7) to WarnAmber
        "returned" -> Color(0xFFDCFCE7) to GoodGreen
        "expired" -> Color(0xFFFEE2E2) to BadRed
        else -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
    }
    StatusPill(status.replaceFirstChar { it.uppercase() }, bg, fg)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DropdownField(
    label: String,
    value: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor()
                .fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { opt ->
                DropdownMenuItem(
                    text = { Text(opt) },
                    onClick = {
                        onSelect(opt)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
fun DateTimePickerButton(
    label: String,
    valueIso: String,
    onValueChange: (String) -> Unit
) {
    val ctx = LocalContext.current
    val ms = remember(valueIso) { AppConstants.parseDateMillis(valueIso, System.currentTimeMillis()) }
    val display = remember(valueIso) { AppConstants.formatDateTimeDisplay(valueIso, ms) }

    OutlinedCard(
        onClick = {
            val cal = Calendar.getInstance().apply { timeInMillis = ms }
            DatePickerDialog(
                ctx,
                { _, y, m, d ->
                    cal.set(Calendar.YEAR, y)
                    cal.set(Calendar.MONTH, m)
                    cal.set(Calendar.DAY_OF_MONTH, d)
                    TimePickerDialog(
                        ctx,
                        { _, hr, min ->
                            cal.set(Calendar.HOUR_OF_DAY, hr)
                            cal.set(Calendar.MINUTE, min)
                            onValueChange(AppConstants.nowIsoLocal(cal.timeInMillis))
                        },
                        cal.get(Calendar.HOUR_OF_DAY),
                        cal.get(Calendar.MINUTE),
                        false
                    ).show()
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            ).show()
        },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Default.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(display, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
            Text("Change", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }
}

private data class ZoneHeatStyle(
    val fill: Color,
    val stroke: Color,
    val count: Int,
    val badgeBg: Color
)

private fun DrawScope.drawCampusBase(
    measurer: TextMeasurer,
    bgCard: Color,
    zoneFill: Color,
    zoneStroke: Color,
    textCol: Color,
    mutedCol: Color,
    selectedZoneName: String? = null,
    activeFill: Color = zoneFill,
    activeStroke: Color = BrandTeal,
    heatStyles: Map<String, ZoneHeatStyle> = emptyMap()
) {
    val sx = size.width / 400f
    val sy = size.height / 430f

    // Campus road network matching layout
    val roadCol = zoneStroke.copy(alpha = 0.55f)
    val polylines = listOf(
        listOf(Offset(0f, 46f), Offset(400f, 32f)),
        listOf(Offset(0f, 152f), Offset(292f, 140f)),
        listOf(Offset(294f, 198f), Offset(400f, 194f)),
        listOf(Offset(0f, 355f), Offset(36f, 336f), Offset(160f, 340f), Offset(375f, 356f)),
        listOf(Offset(88f, 0f), Offset(96f, 150f), Offset(108f, 340f), Offset(108f, 430f)),
        listOf(Offset(290f, 0f), Offset(292f, 198f), Offset(294f, 350f), Offset(292f, 430f))
    )
    polylines.forEach { pts ->
        for (i in 0 until pts.size - 1) {
            drawLine(
                color = roadCol,
                start = Offset(pts[i].x * sx, pts[i].y * sy),
                end = Offset(pts[i + 1].x * sx, pts[i + 1].y * sy),
                strokeWidth = 10f * sx,
                cap = StrokeCap.Round
            )
        }
    }
    val walks = listOf(
        listOf(Offset(192f, 95f), Offset(192f, 128f), Offset(182f, 152f), Offset(188f, 225f), Offset(192f, 342f)),
        listOf(Offset(214f, 345f), Offset(214f, 412f))
    )
    walks.forEach { pts ->
        for (i in 0 until pts.size - 1) {
            drawLine(
                color = roadCol,
                start = Offset(pts[i].x * sx, pts[i].y * sy),
                end = Offset(pts[i + 1].x * sx, pts[i + 1].y * sy),
                strokeWidth = 6f * sx,
                cap = StrokeCap.Round
            )
        }
    }

    // Surrounding unlabeled campus structures
    val decors = listOf(
        listOf(0f, 18f, 72f, 118f),
        listOf(128f, 160f, 32f, 26f),
        listOf(246f, 165f, 32f, 20f),
        listOf(0f, 290f, 68f, 42f),
        listOf(12f, 360f, 56f, 22f),
        listOf(322f, 240f, 64f, 24f),
        listOf(322f, 270f, 64f, 22f),
        listOf(322f, 298f, 64f, 24f),
        listOf(234f, 360f, 26f, 56f)
    )
    val decorFill = zoneStroke.copy(alpha = 0.25f)
    decors.forEach { d ->
        drawRoundRect(
            color = decorFill,
            topLeft = Offset(d[0] * sx, d[1] * sy),
            size = Size(d[2] * sx, d[3] * sy),
            cornerRadius = CornerRadius(6f * sx, 6f * sx)
        )
    }

    // Interactive campus building zones
    AppConstants.ZONES.forEach { z ->
        val isSelected = selectedZoneName == z.name
        val hs = heatStyles[z.name]
        val left = z.x * sx
        val top = z.y * sy
        val w = z.w * sx
        val h = z.h * sy

        val cardFill = when {
            hs != null -> hs.fill
            isSelected -> activeFill
            else -> zoneFill
        }
        val cardStroke = when {
            hs != null -> hs.stroke
            isSelected -> activeStroke
            else -> zoneStroke
        }

        drawRoundRect(
            color = cardFill,
            topLeft = Offset(left, top),
            size = Size(w, h),
            cornerRadius = CornerRadius(9f * sx, 9f * sx)
        )
        drawRoundRect(
            color = cardStroke,
            topLeft = Offset(left, top),
            size = Size(w, h),
            cornerRadius = CornerRadius(9f * sx, 9f * sx),
            style = Stroke(width = if (isSelected || hs != null) 2.5f else 1.5f)
        )

        if (z.isQuad) {
            drawRoundRect(
                color = bgCard,
                topLeft = Offset((z.x + 26) * sx, (z.y + 24) * sy),
                size = Size((z.w - 52) * sx, (z.h - 48) * sy),
                cornerRadius = CornerRadius(8f * sx, 8f * sx)
            )
            drawRoundRect(
                color = zoneStroke.copy(alpha = 0.6f),
                topLeft = Offset((z.x + 26) * sx, (z.y + 24) * sy),
                size = Size((z.w - 52) * sx, (z.h - 48) * sy),
                cornerRadius = CornerRadius(8f * sx, 8f * sx),
                style = Stroke(width = 1f)
            )
            drawRoundRect(
                color = decorFill,
                topLeft = Offset((z.x + 70) * sx, (z.y + 34) * sy),
                size = Size(36f * sx, 32f * sy),
                cornerRadius = CornerRadius(5f * sx, 5f * sx)
            )
        }

        val labelTxt = z.lines.joinToString("\n")
        val layout = measurer.measure(
            text = labelTxt,
            style = TextStyle(color = textCol, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        )
        val cx = left + w / 2f
        val cy = top + h / 2f
        if (z.rotateDeg != 0f) {
            rotate(degrees = z.rotateDeg, pivot = Offset(cx, cy)) {
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(cx - layout.size.width / 2f, cy - layout.size.height / 2f)
                )
            }
        } else {
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(cx - layout.size.width / 2f, cy - layout.size.height / 2f)
            )
        }

        if (hs != null && hs.count > 0) {
            val badgeCenter = Offset(left + w - 12f * sx, top + 11f * sy)
            drawCircle(color = hs.badgeBg, radius = 9f * sx, center = badgeCenter)
            val bLayout = measurer.measure(
                text = "${hs.count}",
                style = TextStyle(color = Color.White, fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold)
            )
            drawText(
                textLayoutResult = bLayout,
                topLeft = Offset(badgeCenter.x - bLayout.size.width / 2f, badgeCenter.y - bLayout.size.height / 2f)
            )
        }
    }

    // North compass indicator
    val compCenter = Offset(377f * sx, 23f * sy)
    drawCircle(color = zoneFill.copy(alpha = 0.92f), radius = 13f * sx, center = compCenter)
    drawCircle(color = zoneStroke, radius = 13f * sx, center = compCenter, style = Stroke(width = 1.2f * sx))
    val nLayout = measurer.measure(
        text = "N",
        style = TextStyle(color = mutedCol, fontSize = 8.sp, fontWeight = FontWeight.Bold)
    )
    drawText(
        textLayoutResult = nLayout,
        topLeft = Offset(compCenter.x - nLayout.size.width / 2f, 11f * sy)
    )
    drawLine(color = BrandTeal, start = Offset(377f * sx, 32f * sy), end = Offset(377f * sx, 24f * sy), strokeWidth = 1.8f * sx, cap = StrokeCap.Round)
    drawLine(color = BrandTeal, start = Offset(374f * sx, 27f * sy), end = Offset(377f * sx, 24f * sy), strokeWidth = 1.8f * sx, cap = StrokeCap.Round)
    drawLine(color = BrandTeal, start = Offset(380f * sx, 27f * sy), end = Offset(377f * sx, 24f * sy), strokeWidth = 1.8f * sx, cap = StrokeCap.Round)
}

@Composable
fun CampusMapCanvas(
    pick: MapPick?,
    onPick: (MapPick) -> Unit,
    onClear: () -> Unit,
    optionalHint: Boolean = true
) {
    val measurer = rememberTextMeasurer()
    val bgCard = MaterialTheme.colorScheme.surfaceVariant
    val zoneFill = MaterialTheme.colorScheme.surface
    val activeFill = MaterialTheme.colorScheme.primaryContainer
    val zoneStroke = MaterialTheme.colorScheme.outline
    val activeStroke = MaterialTheme.colorScheme.primary
    val textCol = MaterialTheme.colorScheme.onSurface
    val mutedCol = MaterialTheme.colorScheme.onSurfaceVariant

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(400f / 430f)
                .clip(RoundedCornerShape(16.dp))
                .background(bgCard)
                .border(1.dp, zoneStroke, RoundedCornerShape(16.dp))
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val mx = ((offset.x / size.width) * 400f).roundToInt().coerceIn(0, 400)
                            val my = ((offset.y / size.height) * 430f).roundToInt().coerceIn(0, 430)
                            val z = CampusMatcher.zoneAt(mx, my)
                            onPick(MapPick(mx, my, z))
                        }
                    }
            ) {
                val sx = size.width / 400f
                val sy = size.height / 430f

                drawCampusBase(
                    measurer = measurer,
                    bgCard = bgCard,
                    zoneFill = zoneFill,
                    zoneStroke = zoneStroke,
                    textCol = textCol,
                    mutedCol = mutedCol,
                    selectedZoneName = pick?.zone,
                    activeFill = activeFill,
                    activeStroke = activeStroke
                )

                // Pin
                if (pick != null) {
                    val px = pick.x * sx
                    val py = pick.y * sy
                    drawCircle(
                        color = HotCoral.copy(alpha = 0.25f),
                        radius = 18f * sx,
                        center = Offset(px, py)
                    )
                    drawCircle(
                        color = HotCoral,
                        radius = 9f * sx,
                        center = Offset(px, py)
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 3.5f * sx,
                        center = Offset(px, py)
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.Place, contentDescription = null, tint = HotCoral, modifier = Modifier.size(16.dp))
                Text(
                    text = pick?.zone ?: if (optionalHint) "Tap map to pin location (optional)" else "Tap map to mark the spot",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (pick != null) {
                TextButton(onClick = onClear, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                    Text("Clear pin", fontSize = 12.sp)
                }
            }
        }
    }
}

private data class HeatPlotPoint(
    val x: Float,
    val y: Float,
    val isLost: Boolean
)

@Composable
fun CampusLossHeatmapCard(
    lostReports: List<LostReport>,
    privItems: List<FoundItem>
) {
    var mode by remember { mutableStateOf("all") }
    val measurer = rememberTextMeasurer()
    val bgCard = MaterialTheme.colorScheme.surfaceVariant
    val zoneFill = MaterialTheme.colorScheme.surface
    val zoneStroke = MaterialTheme.colorScheme.outline
    val textCol = MaterialTheme.colorScheme.onSurface
    val mutedCol = MaterialTheme.colorScheme.onSurfaceVariant

    val (points, zoneCounts, ranked) = remember(lostReports, privItems, mode) {
        val pts = ArrayList<HeatPlotPoint>()
        val counts = LinkedHashMap<String, Int>()
        AppConstants.ZONES.forEach { counts[it.name] = 0 }

        fun addIncident(zoneRaw: String, px: Int?, py: Int?, isLost: Boolean) {
            val zMatch = AppConstants.ZONES.firstOrNull { it.name.equals(zoneRaw.trim(), ignoreCase = true) }
            val key = zMatch?.name ?: if (zoneRaw.isBlank() || zoneRaw == "Not specified") "Campus grounds" else zoneRaw
            counts[key] = (counts[key] ?: 0) + 1
            val fx = px?.takeIf { it > 0 }?.toFloat() ?: zMatch?.let { it.x + it.w / 2f }
            val fy = py?.takeIf { it > 0 }?.toFloat() ?: zMatch?.let { it.y + it.h / 2f }
            if (fx != null && fy != null) {
                pts.add(HeatPlotPoint(fx, fy, isLost))
            }
        }

        if (mode == "all" || mode == "lost") {
            lostReports.forEach { l -> addIncident(l.zone, l.x, l.y, isLost = true) }
        }
        if (mode == "all" || mode == "found") {
            privItems.forEach { i -> addIncident(i.loc, i.x, i.y, isLost = false) }
        }
        val sorted = counts.entries.filter { it.value > 0 }.sortedByDescending { it.value }.map { it.key to it.value }
        Triple(pts, counts, sorted)
    }

    val maxZone = max(1, AppConstants.ZONES.maxOfOrNull { zoneCounts[it.name] ?: 0 } ?: 1)
    val heatStyles = remember(zoneCounts, maxZone) {
        val map = HashMap<String, ZoneHeatStyle>()
        AppConstants.ZONES.forEach { z ->
            val cnt = zoneCounts[z.name] ?: 0
            if (cnt > 0) {
                val t = (cnt.toFloat() / maxZone).coerceIn(0f, 1f)
                val style = when {
                    t >= 0.7f -> ZoneHeatStyle(Color(0xFFE11D48).copy(alpha = 0.24f), Color(0xFFE11D48), cnt, Color(0xFFE11D48))
                    t >= 0.35f -> ZoneHeatStyle(HotCoral.copy(alpha = 0.22f), HotCoral, cnt, HotCoral)
                    else -> ZoneHeatStyle(WarnAmber.copy(alpha = 0.20f), WarnAmber, cnt, WarnAmber)
                }
                map[z.name] = style
            }
        }
        map
    }

    val topHotspot = ranked.firstOrNull()?.let { "${it.first} (${it.second})" } ?: "No incidents yet"

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Campus Map Loss Heatmap", fontWeight = FontWeight.Bold, fontSize = 16.5.sp)
            Text(
                "Top hotspot: $topHotspot · ${lostReports.size} lost, ${privItems.size} found",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = mode == "all", onClick = { mode = "all" }, label = { Text("All (${lostReports.size + privItems.size})", fontSize = 11.5.sp) })
                FilterChip(selected = mode == "lost", onClick = { mode = "lost" }, label = { Text("Lost (${lostReports.size})", fontSize = 11.5.sp) })
                FilterChip(selected = mode == "found", onClick = { mode = "found" }, label = { Text("Found (${privItems.size})", fontSize = 11.5.sp) })
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(400f / 430f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(bgCard)
                    .border(1.dp, zoneStroke, RoundedCornerShape(16.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val sx = size.width / 400f
                    val sy = size.height / 430f

                    drawCampusBase(
                        measurer = measurer,
                        bgCard = bgCard,
                        zoneFill = zoneFill,
                        zoneStroke = zoneStroke,
                        textCol = textCol,
                        mutedCol = mutedCol,
                        heatStyles = heatStyles
                    )

                    points.forEach { p ->
                        val c = Offset(p.x * sx, p.y * sy)
                        val pinCol = if (p.isLost) Color(0xFFE11D48) else BrandTeal
                        drawCircle(color = WarnAmber.copy(alpha = 0.14f), radius = 22f * sx, center = c)
                        drawCircle(color = pinCol.copy(alpha = 0.28f), radius = 11f * sx, center = c)
                        drawCircle(color = pinCol, radius = 3.5f * sx, center = c)
                        drawCircle(color = Color.White, radius = 3.5f * sx, center = c, style = Stroke(width = 1.2f * sx))
                    }
                }
            }

            // Legend bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Brush.horizontalGradient(listOf(WarnAmber, HotCoral, Color(0xFFE11D48))))
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Low frequency", fontSize = 10.5.sp, color = mutedCol)
                    Text("Moderate", fontSize = 10.5.sp, color = mutedCol)
                    Text("High hotspot", fontSize = 10.5.sp, color = mutedCol)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFE11D48)))
                        Text("Lost report", fontSize = 11.sp, color = mutedCol)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(BrandTeal))
                        Text("Found item", fontSize = 11.sp, color = mutedCol)
                    }
                }
            }

            if (ranked.isNotEmpty()) {
                val maxListCount = max(1, ranked.first().second)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Zone Incident Breakdown", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    ranked.forEach { (zoneName, cnt) ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(zoneName, fontSize = 12.sp, modifier = Modifier.width(125.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                                Box(Modifier.fillMaxWidth(cnt.toFloat() / maxListCount).fillMaxHeight().background(HotCoral))
                            }
                            Text("$cnt", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CloseableDialog(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp)
                .heightIn(max = 720.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                        if (!subtitle.isNullOrBlank()) {
                            Spacer(Modifier.height(3.dp))
                            Text(subtitle, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
                Spacer(Modifier.height(12.dp))
                content()
            }
        }
    }
}

@Composable
fun InAppBannerOverlay(
    banner: InAppBannerData?,
    onTap: (InAppBannerData) -> Unit,
    onDismiss: () -> Unit
) {
    LaunchedEffect(banner?.id) {
        if (banner != null) {
            kotlinx.coroutines.delay(7500L)
            onDismiss()
        }
    }
    AnimatedVisibility(
        visible = banner != null,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut()
    ) {
        banner?.let { b ->
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 8.dp,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .border(
                        1.5.dp,
                        if (b.isAlert) HotCoral else BrandTeal,
                        RoundedCornerShape(16.dp)
                    )
                    .clickable { onTap(b) }
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (b.isAlert) HotCoral.copy(alpha = 0.14f) else BrandTeal.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = if (b.isAlert) HotCoral else BrandTeal
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(b.title, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(b.body, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}
