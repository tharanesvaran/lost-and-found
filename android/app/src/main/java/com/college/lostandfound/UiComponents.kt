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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.util.Calendar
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

                // Main campus road paths
                val roadCol = zoneStroke.copy(alpha = 0.7f)
                val roads = listOf(
                    Offset(0f, 12f) to Offset(400f, 12f),
                    Offset(95f, 83f) to Offset(335f, 74f),
                    Offset(0f, 222f) to Offset(270f, 193f),
                    Offset(90f, 20f) to Offset(132f, 430f),
                    Offset(262f, 15f) to Offset(300f, 430f),
                    Offset(188f, 128f) to Offset(215f, 430f)
                )
                roads.forEach { (a, b) ->
                    drawLine(
                        color = roadCol,
                        start = Offset(a.x * sx, a.y * sy),
                        end = Offset(b.x * sx, b.y * sy),
                        strokeWidth = 7f * sx
                    )
                }

                // Zones
                AppConstants.ZONES.forEach { z ->
                    val isSelected = pick?.zone == z.name
                    val left = z.x * sx
                    val top = z.y * sy
                    val w = z.w * sx
                    val h = z.h * sy
                    drawRoundRect(
                        color = if (isSelected) activeFill else zoneFill,
                        topLeft = Offset(left, top),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(10f * sx, 10f * sx)
                    )
                    drawRoundRect(
                        color = if (isSelected) activeStroke else zoneStroke,
                        topLeft = Offset(left, top),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(10f * sx, 10f * sx),
                        style = Stroke(width = if (isSelected) 3f else 1.5f)
                    )
                    val labelTxt = z.lines.joinToString("\n")
                    val layout = measurer.measure(
                        text = labelTxt,
                        style = TextStyle(color = textCol, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    )
                    drawText(
                        textLayoutResult = layout,
                        topLeft = Offset(
                            left + (w - layout.size.width) / 2f,
                            top + (h - layout.size.height) / 2f
                        )
                    )
                }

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
