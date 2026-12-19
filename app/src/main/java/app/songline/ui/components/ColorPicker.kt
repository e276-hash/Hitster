package app.songline.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.dp
import app.songline.theme.LocalSongTheme

private val QUICK = listOf(
    0xFFFF2DA0, 0xFFE83E9B, 0xFF7B3FE4, 0xFF3D7BFF, 0xFF00E5FF, 0xFF39FF14,
    0xFFB6FF00, 0xFFFFC83D, 0xFFFF7A00, 0xFFFF2A2A, 0xFFFFFFFF, 0xFF000000,
)

private fun hsvOf(c: Color): FloatArray {
    val a = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), a)
    return a
}

private fun hexOf(c: Color): String = "%08X".format(c.toArgb())

@Composable
fun ColorPickerDialog(
    title: String,
    initial: Color,
    confirmText: String,
    cancelText: String,
    onDismiss: () -> Unit,
    onConfirm: (Color) -> Unit,
) {
    val t = LocalSongTheme.current
    val init = remember { hsvOf(initial) }
    var hue by remember { mutableFloatStateOf(init[0]) }
    var sat by remember { mutableFloatStateOf(init[1]) }
    var value by remember { mutableFloatStateOf(init[2]) }
    var alpha by remember { mutableFloatStateOf(initial.alpha) }
    var hex by remember { mutableStateOf(hexOf(initial)) }
    val color = Color.hsv(hue, sat, value, alpha)

    fun setFrom(c: Color) {
        val h = hsvOf(c)
        hue = h[0]; sat = h[1]; value = h[2]; alpha = c.alpha
        hex = hexOf(c)
    }

    SongDialog(onDismiss = onDismiss, title = title, confirmText = confirmText, onConfirm = { onConfirm(color) }, dismissText = cancelText) {
        Box(
            Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(16.dp))
                .background(Brush.horizontalGradient(listOf(Color.DarkGray, Color.Gray)))
                .border(1.dp, t.borderC, RoundedCornerShape(16.dp)),
        ) { Box(Modifier.fillMaxSize().background(color)) }
        Spacer(Modifier.height(8.dp))
        PickerSlider("H", hue, 0f..360f, Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) })) { hue = it; hex = hexOf(Color.hsv(hue, sat, value, alpha)) }
        PickerSlider("S", sat, 0f..1f, Brush.horizontalGradient(listOf(Color.hsv(hue, 0f, value), Color.hsv(hue, 1f, value)))) { sat = it; hex = hexOf(Color.hsv(hue, sat, value, alpha)) }
        PickerSlider("V", value, 0f..1f, Brush.horizontalGradient(listOf(Color.Black, Color.hsv(hue, sat, 1f)))) { value = it; hex = hexOf(Color.hsv(hue, sat, value, alpha)) }
        PickerSlider("A", alpha, 0f..1f, Brush.horizontalGradient(listOf(Color.Transparent, Color.hsv(hue, sat, value)))) { alpha = it; hex = hexOf(Color.hsv(hue, sat, value, alpha)) }
        OutlinedTextField(
            value = hex,
            onValueChange = { s ->
                val clean = s.uppercase().filter { it in "0123456789ABCDEF" }.take(8)
                hex = clean
                if (clean.length == 8) clean.toLongOrNull(16)?.let { setFromNoHex(Color(it)) { h, s2, v, a -> hue = h; sat = s2; value = v; alpha = a } }
            },
            label = { Text("ARGB (hex)") }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp), colors = songFieldColors(),
        )
        Spacer(Modifier.height(10.dp))
        FlowRowSimple {
            QUICK.forEach { q ->
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(Color(q)).border(1.dp, t.borderC, CircleShape)
                        .clickable { setFrom(Color(q)) },
                )
            }
        }
    }
}

private inline fun setFromNoHex(c: Color, apply: (Float, Float, Float, Float) -> Unit) {
    val h = hsvOf(c)
    apply(h[0], h[1], h[2], c.alpha)
}

@Composable
private fun PickerSlider(label: String, v: Float, range: ClosedFloatingPointRange<Float>, track: Brush, onChange: (Float) -> Unit) {
    val t = LocalSongTheme.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(18.dp), color = t.textSecondaryC)
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(track))
            Slider(
                value = v, onValueChange = onChange, valueRange = range,
                colors = SliderDefaults.colors(thumbColor = t.textC, activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent),
            )
        }
    }
}

/** Minimal wrapping row (avoids experimental FlowRow API). */
@Composable
fun FlowRowSimple(spacing: Int = 8, content: @Composable () -> Unit) {
    Layout(content = content) { measurables, constraints ->
        val gap = spacing.dp.roundToPx()
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        var x = 0; var y = 0; var rowH = 0
        val positions = ArrayList<Pair<Int, Int>>()
        for (p in placeables) {
            if (x + p.width > constraints.maxWidth && x > 0) { x = 0; y += rowH + gap; rowH = 0 }
            positions.add(x to y)
            x += p.width + gap
            rowH = maxOf(rowH, p.height)
        }
        layout(constraints.maxWidth, y + rowH) {
            placeables.forEachIndexed { i, p -> p.place(positions[i].first, positions[i].second) }
        }
    }
}
