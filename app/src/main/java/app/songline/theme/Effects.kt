package app.songline.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/** Soft neon halo drawn behind a rounded rectangle (layered translucent fills, works on every API level). */
fun Modifier.neonGlow(color: Color, strength: Float, corner: Dp = 24.dp): Modifier {
    if (strength <= 0.02f) return this
    return this.drawBehind {
        val maxR = 24.dp.toPx() * strength
        val steps = 8
        for (i in steps downTo 1) {
            val f = i / steps.toFloat()
            val grow = maxR * f
            drawRoundRect(
                color = color.copy(alpha = (0.035f + 0.05f * (1f - f)) * (0.5f + strength)),
                topLeft = Offset(-grow, -grow),
                size = Size(size.width + grow * 2, size.height + grow * 2),
                cornerRadius = CornerRadius(corner.toPx() + grow),
            )
        }
    }
}

@Composable
fun SongBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val t = LocalSongTheme.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                if (!t.gradientEnabled) {
                    drawRect(t.bgC)
                } else {
                    val brush = when (t.gradientStyle) {
                        GradientStyle.VERTICAL -> Brush.verticalGradient(listOf(t.bgC, t.bgEndC))
                        GradientStyle.DIAGONAL -> Brush.linearGradient(
                            colors = listOf(t.bgC, t.bgEndC),
                            start = Offset(0f, 0f),
                            end = Offset(size.width, size.height),
                        )
                        else -> Brush.radialGradient(
                            colors = listOf(t.bgEndC, t.bgC),
                            center = Offset(size.width / 2f, size.height * 0.35f),
                            radius = size.maxDimension * 0.85f,
                        )
                    }
                    drawRect(brush)
                }
            },
    ) {
        BackgroundEffect(t, Modifier.fillMaxSize())
        content()
    }
}

@Composable
fun BackgroundEffect(t: ThemeSpec, modifier: Modifier = Modifier) {
    if (t.bgEffect == BgEffect.NONE || t.bgEffectIntensity <= 0.01f) return
    val time: State<Float> = if (t.animations) {
        rememberInfiniteTransition(label = "bgfx").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(30000, easing = LinearEasing)),
            label = "bgfxT",
        )
    } else {
        remember { mutableStateOf(0.3f) }
    }
    val particles = remember {
        List(48) { i ->
            val r = Random(i * 7919 + 13)
            floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat())
        }
    }
    val paint = remember { android.graphics.Paint().apply { isAntiAlias = true } }
    val neon = t.neonC
    val accent = t.accentC
    val count = (particles.size * t.bgEffectIntensity).toInt().coerceIn(4, particles.size)
    val strength = 0.10f + 0.28f * t.bgEffectIntensity

    Canvas(modifier) {
        val tm = time.value
        when (t.bgEffect) {
            BgEffect.STARS -> for (i in 0 until count) {
                val p = particles[i]
                val tw = 0.5f + 0.5f * sin((2.0 * PI * (tm * (3 + (p[3] * 4).toInt()) + p[2])).toFloat())
                drawCircle(
                    color = (if (i % 3 == 0) accent else neon).copy(alpha = strength * (0.3f + 0.7f * tw)),
                    radius = (1.2f + p[3] * 2.6f) * density,
                    center = Offset(p[0] * size.width, p[1] * size.height),
                )
            }
            BgEffect.NOTES -> {
                for (i in 0 until count) {
                    val p = particles[i]
                    val k = 1 + (p[3] * 2).toInt()
                    val prog = (tm * k + p[1]) % 1f
                    val x = p[0] * size.width + sin((2.0 * PI * (prog * 2 + p[2])).toFloat()) * 18.dp.toPx()
                    val y = size.height * (1f - prog)
                    val fade = sin((PI * prog).toFloat()).coerceAtLeast(0f)
                    paint.color = (if (i % 2 == 0) neon else accent).copy(alpha = strength * fade).toArgb()
                    paint.textSize = (16f + 20f * p[2]) * density
                    drawContext.canvas.nativeCanvas.drawText(if (i % 3 == 0) "\u266B" else "\u266A", x, y, paint)
                }
            }
            BgEffect.SPARKS -> for (i in 0 until count) {
                val p = particles[i]
                val k = 1 + (p[3] * 3).toInt()
                val prog = (tm * k * 2 + p[1]) % 1f
                val fade = sin((PI * prog).toFloat()).coerceAtLeast(0f)
                drawCircle(
                    color = (if (i % 2 == 0) neon else accent).copy(alpha = strength * 1.2f * fade),
                    radius = (1.5f + 2.5f * p[2]) * density,
                    center = Offset(p[0] * size.width + sin(prog * 9f + p[2] * 6f) * 10.dp.toPx(), size.height * (1f - prog)),
                )
            }
            BgEffect.EQUALIZER -> drawEqualizer(tm, neon, accent, strength)
            else -> Unit
        }
    }
}

private fun DrawScope.drawEqualizer(tm: Float, c1: Color, c2: Color, strength: Float) {
    val bars = 30
    val gap = 4.dp.toPx()
    val w = (size.width - gap * (bars + 1)) / bars
    for (i in 0 until bars) {
        val phase = (2.0 * PI * (tm * 40) + i * 0.65).toFloat()
        val h = size.height * 0.28f * (0.12f + 0.88f * abs(sin(phase))) * (0.5f + 0.5f * abs(sin(i * 1.7f)))
        drawRoundRect(
            color = (if (i % 2 == 0) c1 else c2).copy(alpha = strength * 0.8f),
            topLeft = Offset(gap + i * (w + gap), size.height - h),
            size = Size(w, h),
            cornerRadius = CornerRadius(w / 2f),
        )
    }
}
