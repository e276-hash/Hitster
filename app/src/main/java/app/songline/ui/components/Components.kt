package app.songline.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.songline.theme.LocalSongTheme
import app.songline.theme.neonGlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class ButtonStyle { PRIMARY, OUTLINE }

@Composable
fun NeonButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.PRIMARY,
    height: Dp = 64.dp,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    color: Color? = null,
    fontSize: Int = 19,
) {
    val t = LocalSongTheme.current
    val shape = RoundedCornerShape(t.buttonCorner.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && t.animations) 0.96f else 1f, spring(), label = "btnScale")
    val base = color ?: t.buttonC
    val primary = style == ButtonStyle.PRIMARY
    val fillBrush: Brush = if (primary) {
        if (t.buttonGradient) Brush.horizontalGradient(listOf(base, lerp(base, t.secondaryC, 0.5f))) else SolidColor(base)
    } else SolidColor(t.cardC.copy(alpha = t.surfaceAlpha * 0.55f))
    Box(
        modifier = modifier
            .height(height)
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else 0.4f }
            .neonGlow(base, if (primary) t.glow else t.glow * 0.45f, t.buttonCorner.dp)
            .clip(shape)
            .background(fillBrush)
            .border(
                width = if (primary) 0.dp else maxOf(t.borderWidth, 1.5f).dp,
                color = if (primary) Color.Transparent else t.borderC,
                shape = shape,
            )
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (icon != null) {
                Icon(icon, null, tint = if (primary) t.buttonTextC else t.textC, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = text.uppercase(),
                color = if (primary) t.buttonTextC else t.textC,
                fontWeight = FontWeight.Black,
                fontSize = fontSize.sp,
                letterSpacing = 0.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Rounded glass-like surface used for cards, list rows and setting groups. */
@Composable
fun SongSurface(
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    glowColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val t = LocalSongTheme.current
    val shape = RoundedCornerShape(t.cardCorner.dp)
    var m = modifier
    if (glowColor != null) m = m.neonGlow(glowColor, t.glow * 0.6f, t.cardCorner.dp)
    m = m
        .shadow(
            elevation = (t.shadow * 14f).dp, shape = shape,
            ambientColor = Color.Black, spotColor = Color.Black,
        )
        .clip(shape)
        .background(t.cardC.copy(alpha = t.surfaceAlpha))
        .border(t.borderWidth.dp, borderColor ?: t.borderC.copy(alpha = 0.6f), shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Box(m, content = content)
}

@Composable
fun SongTopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    val t = LocalSongTheme.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = t.textC, modifier = Modifier.size(28.dp))
            }
        } else Spacer(Modifier.width(12.dp))
        Text(
            title.uppercase(), color = t.textC, style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    val t = LocalSongTheme.current
    Text(
        text, color = t.textSecondaryC, style = MaterialTheme.typography.titleMedium,
        modifier = modifier.padding(start = 4.dp, top = 22.dp, bottom = 10.dp),
    )
}

/** Themed AlertDialog – dialog colors come from the Design-Studio. */
@Composable
fun SongDialog(
    onDismiss: () -> Unit,
    title: String,
    confirmText: String? = null,
    onConfirm: (() -> Unit)? = null,
    dismissText: String? = null,
    content: @Composable () -> Unit,
) {
    val t = LocalSongTheme.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = t.dialogC,
        titleContentColor = t.textC,
        textContentColor = t.textC.copy(alpha = 0.9f),
        shape = RoundedCornerShape(t.cardCorner.dp),
        title = { Text(title, fontWeight = FontWeight.Black) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { content() } },
        confirmButton = {
            if (confirmText != null && onConfirm != null) TextButton(onClick = onConfirm) {
                Text(confirmText.uppercase(), color = t.neonC, fontWeight = FontWeight.Black)
            }
        },
        dismissButton = {
            if (dismissText != null) TextButton(onClick = onDismiss) {
                Text(dismissText.uppercase(), color = t.textSecondaryC, fontWeight = FontWeight.Bold)
            }
        },
    )
}

@Composable
fun songFieldColors(): TextFieldColors {
    val t = LocalSongTheme.current
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = t.textC, unfocusedTextColor = t.textC,
        focusedBorderColor = t.neonC, unfocusedBorderColor = t.borderC,
        focusedLabelColor = t.neonC, unfocusedLabelColor = t.textSecondaryC,
        cursorColor = t.neonC,
        focusedContainerColor = t.cardC.copy(alpha = 0.4f), unfocusedContainerColor = t.cardC.copy(alpha = 0.4f),
    )
}

@Composable
fun SongField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    keyboardType: androidx.compose.ui.text.input.KeyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
    trailing: @Composable (() -> Unit)? = null,
) {
    val t = LocalSongTheme.current
    OutlinedTextField(
        value = value, onValueChange = onValueChange, label = { Text(label) },
        singleLine = singleLine, modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(minOf(t.cardCorner, 20).dp),
        colors = songFieldColors(),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = keyboardType),
        trailingIcon = trailing,
    )
}

@Composable
fun SongSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val t = LocalSongTheme.current
    Switch(
        checked = checked, onCheckedChange = onChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = t.buttonTextC, checkedTrackColor = t.neonC,
            uncheckedThumbColor = t.textC, uncheckedTrackColor = t.cardC, uncheckedBorderColor = t.borderC,
        ),
    )
}

@Composable
fun SettingRow(title: String, subtitle: String? = null, trailing: @Composable () -> Unit, onClick: (() -> Unit)? = null) {
    SongSurface(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (subtitle != null) Text(subtitle, color = LocalSongTheme.current.textSecondaryC, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

@Composable
fun StepperRow(title: String, value: Int, range: IntRange, onChange: (Int) -> Unit, subtitle: String? = null) {
    val t = LocalSongTheme.current
    SettingRow(title, subtitle, trailing = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Icons.Filled.Remove, enabled = value > range.first) { onChange(value - 1) }
            Text(value.toString(), color = t.neonC, fontWeight = FontWeight.Black, fontSize = 22.sp, modifier = Modifier.widthIn(min = 38.dp), textAlign = TextAlign.Center)
            RoundIconButton(Icons.Filled.Add, enabled = value < range.last) { onChange(value + 1) }
        }
    })
}

@Composable
fun RoundIconButton(icon: ImageVector, enabled: Boolean = true, size: Dp = 40.dp, tint: Color? = null, onClick: () -> Unit) {
    val t = LocalSongTheme.current
    Box(
        Modifier.size(size).clip(CircleShape).background(t.cardC).border(1.dp, t.borderC, CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = (tint ?: t.textC).copy(alpha = if (enabled) 1f else 0.3f), modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
fun ChipChoice(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val t = LocalSongTheme.current
    val shape = RoundedCornerShape(t.buttonCorner.dp)
    Box(
        modifier.clip(shape)
            .background(if (selected) t.neonC.copy(alpha = 0.22f) else t.cardC.copy(alpha = 0.7f))
            .border(if (selected) 2.dp else 1.dp, if (selected) t.neonC else t.borderC, shape)
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontWeight = FontWeight.Bold, color = if (selected) t.neonC else t.textC, maxLines = 1) }
}

@Composable
fun RadioCard(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit = {}) {
    val t = LocalSongTheme.current
    SongSurface(Modifier.fillMaxWidth(), borderColor = if (selected) t.neonC else null, glowColor = if (selected) t.neonC else null, onClick = onClick) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(subtitle, color = t.textSecondaryC)
                }
                RadioButton(
                    selected = selected, onClick = onClick,
                    colors = RadioButtonDefaults.colors(selectedColor = t.neonC, unselectedColor = t.borderC),
                )
            }
            content()
        }
    }
}

/** Waveform illustration. [highlight] marks the "preview" window like in the mode selector. */
@Composable
fun Waveform(modifier: Modifier = Modifier, highlight: ClosedFloatingPointRange<Float>? = null, dimAfter: Float? = null) {
    val t = LocalSongTheme.current
    Canvas(modifier.fillMaxWidth().height(90.dp)) {
        val bars = 46
        val step = size.width / bars
        for (i in 0 until bars) {
            val x = step * (i + 0.5f)
            val h = size.height * (0.15f + 0.85f * abs(sin(i * 0.55f) * cos(i * 0.21f + 1f)))
            val pos = i / bars.toFloat()
            val inWin = highlight == null || pos in highlight
            val beforeDim = dimAfter == null || pos <= dimAfter
            val a = if (!inWin) 0.28f else if (!beforeDim) 0.35f else 1f
            drawLine(
                color = t.textC.copy(alpha = a), start = Offset(x, (size.height - h) / 2f),
                end = Offset(x, (size.height + h) / 2f), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round,
            )
        }
        if (highlight != null) {
            val l = highlight.start * size.width
            val r = highlight.endInclusive * size.width
            drawRoundRect(t.neonC.copy(alpha = 0.12f), Offset(l, 0f), Size(r - l, size.height), androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()))
            val st = Stroke(3.dp.toPx())
            drawRoundRect(t.textC, Offset(l, 0f), Size(r - l, size.height), androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()), style = st)
        }
    }
}

/** Original app logo: neon wordmark + timeline underline. */
@Composable
fun SonglineLogo(modifier: Modifier = Modifier, textSize: Int = 54) {
    val t = LocalSongTheme.current
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                "SONGLINE", fontSize = textSize.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp, maxLines = 1,
                style = TextStyle(
                    color = t.neonC,
                    shadow = Shadow(t.neonC, Offset.Zero, 38f * (0.3f + t.glow)),
                ),
            )
            Text(
                "SONGLINE", fontSize = textSize.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp, maxLines = 1,
                style = TextStyle(color = Color.Transparent, drawStyle = Stroke(width = 3f)),
                modifier = Modifier.graphicsLayer { alpha = 0.95f },
            )
        }
        Spacer(Modifier.height(6.dp))
        Canvas(Modifier.fillMaxWidth(0.7f).height(18.dp)) {
            val y = size.height / 2f
            drawLine(t.neonC.copy(alpha = 0.8f), Offset(0f, y), Offset(size.width, y), 3.dp.toPx(), StrokeCap.Round)
            for (i in 0..4) {
                val x = size.width * (i / 4f)
                drawCircle(if (i == 2) t.textC else t.neonC, if (i == 2) 7.dp.toPx() else 5.dp.toPx(), Offset(x, y))
            }
        }
    }
}

/** Big animated music graphic: rotating record, pulsing rings and radial equalizer bars. */
@Composable
fun MusicHero(modifier: Modifier = Modifier) {
    val t = LocalSongTheme.current
    val anim = t.animations
    val tr = rememberInfiniteTransition(label = "hero")
    val rot by tr.animateFloat(0f, 360f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "rot")
    val pulse by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "pulse")
    val ph by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(3000, easing = LinearEasing)), label = "ph")
    Canvas(modifier) {
        val c = center
        val R = size.minDimension / 2f
        val p = if (anim) pulse else 0.5f
        val rotation = if (anim) rot else 20f
        val phase = if (anim) ph else 0.25f
        // pulsing glow rings
        for (i in 3 downTo 1) {
            drawCircle(t.neonC.copy(alpha = (0.05f + 0.04f * p) * (4 - i)), R * (0.62f + 0.08f * i) + R * 0.03f * p, c)
        }
        // radial equalizer bars
        val bars = 64
        for (i in 0 until bars) {
            val a = (2.0 * PI * i / bars).toFloat()
            val amp = 0.35f + 0.65f * abs(sin(i * 0.55f + (2.0 * PI * phase * 2.0).toFloat())) * (0.6f + 0.4f * abs(sin(i * 1.3f)))
            val r0 = R * 0.68f
            val r1 = r0 + R * 0.30f * amp
            drawLine(
                color = if (i % 2 == 0) t.neonC else t.accentC,
                start = Offset(c.x + cos(a) * r0, c.y + sin(a) * r0),
                end = Offset(c.x + cos(a) * r1, c.y + sin(a) * r1),
                strokeWidth = R * 0.028f, cap = StrokeCap.Round,
            )
        }
        // record
        val rr = R * 0.62f
        drawCircle(Color(0xFF0B0B10), rr, c)
        for (g in 0 until 9) drawCircle(Color.White.copy(alpha = 0.06f), rr * (0.42f + g * 0.06f), c, style = Stroke(1.dp.toPx()))
        rotate(rotation, c) {
            drawArc(
                brush = Brush.sweepGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = 0.22f), Color.Transparent, Color.Transparent, Color.White.copy(alpha = 0.16f), Color.Transparent),
                    center = c,
                ),
                startAngle = 0f, sweepAngle = 360f, useCenter = true,
                topLeft = Offset(c.x - rr, c.y - rr), size = Size(rr * 2, rr * 2),
            )
            val label = rr * 0.38f
            drawCircle(Brush.linearGradient(listOf(t.primaryC, t.secondaryC), Offset(c.x - label, c.y - label), Offset(c.x + label, c.y + label)), label, c)
            drawCircle(Color.White.copy(alpha = 0.85f), label * 0.5f, Offset(c.x + label * 0.45f, c.y), style = Stroke(2.dp.toPx()))
        }
        drawCircle(Color(0xFF0B0B10), rr * 0.07f, c)
        drawCircle(t.neonC.copy(alpha = 0.9f), rr, c, style = Stroke(2.5.dp.toPx()))
    }
}

/** Bottom navigation for the top-level screens; colors come from the theme's navigation settings. */
data class NavItem(val route: String, val label: String, val icon: ImageVector)

@Composable
fun SongNavBar(items: List<NavItem>, current: String?, onNavigate: (String) -> Unit) {
    val t = LocalSongTheme.current
    val shape = RoundedCornerShape(topStart = t.cardCorner.dp, topEnd = t.cardCorner.dp)
    Row(
        Modifier.fillMaxWidth().neonGlow(t.navSelC, t.glow * 0.25f, t.cardCorner.dp)
            .clip(shape).background(t.navC).border(t.borderWidth.dp, t.borderC.copy(alpha = 0.5f), shape)
            .navigationBarsPadding().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        items.forEach { item ->
            val sel = item.route == current
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { onNavigate(item.route) }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(item.icon, null, tint = if (sel) t.navSelC else t.textSecondaryC, modifier = Modifier.size(if (sel) 28.dp else 24.dp))
                Text(item.label, fontSize = 11.sp, fontWeight = if (sel) FontWeight.Black else FontWeight.Medium, color = if (sel) t.navSelC else t.textSecondaryC, maxLines = 1)
            }
        }
    }
}

@Composable
fun ScreenColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxSize().statusBarsPadding(), content = content)
}
