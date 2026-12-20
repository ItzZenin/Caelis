package com.caelis.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.caelis.app.ui.theme.Palette

private object LogoPaths {
    val laurel = listOf(
        "M6.436 8a8.6 8.6 0 0 0 -.436 2.727c0 4.017 2.686 7.273 6 7.273s6 -3.256 6 -7.273a8.6 8.6 0 0 0 -.436 -2.727",
        "M14.5 21s-.682 -3 -2.5 -3s-2.5 3 -2.5 3",
        "M5.48 5.23c-.292 1.666 1.02 2.77 1.02 2.77s1.603 -.563 1.895 -2.23c.292 -1.666 -1.02 -2.77 -1.02 -2.77s-1.603 .563 -1.895 2.23",
        "M18.52 5.23c.292 1.666 -1.02 2.77 -1.02 2.77s-1.603 -.563 -1.895 -2.23c-.292 -1.666 1.02 -2.77 1.02 -2.77s1.603 .563 1.895 2.23",
        "M2.906 12.14c1.281 1.266 3.016 .76 3.016 .76s.454 -1.772 -.828 -3.04c-1.281 -1.265 -3.016 -.76 -3.016 -.76s-.454 1.772 .828 3.04",
        "M21.094 12.14c-1.281 1.266 -3.016 .76 -3.016 .76s-.454 -1.772 .828 -3.04c1.28 -1.266 3.016 -.76 3.016 -.76s.454 1.772 -.828 3.04",
        "M6.267 18.826c1.5 -.575 1.733 -2.19 1.733 -2.19s-1.267 -1.038 -2.767 -.462c-1.5 .575 -1.733 2.19 -1.733 2.19s1.267 1.038 2.767 .462",
        "M17.734 18.826c-1.5 -.575 -1.734 -2.19 -1.734 -2.19s1.267 -1.038 2.767 -.462c1.5 .575 1.733 2.19 1.733 2.19s-1.267 1.038 -2.767 .462",
    ).map { PathParser().parsePathString(it).toPath() }

    val flame: Path = PathParser().parsePathString(
        "M12 10.941c2.333 -3.308 .167 -7.823 -1 -8.941c0 3.395 -2.235 5.299 -3.667 6.706c-1.43 1.408 -2.333 3.294 -2.333 5.588" +
            "c0 3.704 3.134 6.706 7 6.706c3.866 0 7 -3.002 7 -6.706c0 -1.712 -1.232 -4.403 -2.333 -5.588c-2.084 3.353 -3.257 3.353 -4.667 2.235"
    ).toPath()
}

private fun DrawScope.trimmed(path: Path, fraction: Float): Path {
    if (fraction >= 1f) return path
    val pm = PathMeasure().apply { setPath(path, false) }
    return Path().also { out -> pm.getSegment(0f, pm.length * fraction, out, true) }
}

@Composable
fun CaelisLogo(
    size: Dp,
    modifier: Modifier = Modifier,
    reveal: Float = 1f,
    alive: Boolean = true,
    gold: Color = Palette.Gold,
) {
    val inf = rememberInfiniteTransition(label = "logo")
    val breathe by inf.animateFloat(0.92f, 1.06f, infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b")
    val sway by inf.animateFloat(-3f, 3f, infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "s")
    val glow by inf.animateFloat(0.35f, 0.7f, infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Reverse), label = "g")

    Canvas(modifier.size(size)) {
        val k = this.size.minDimension / 24f
        val n = LogoPaths.laurel.size
        val flameIn = ((reveal - 0.55f) / 0.45f).coerceIn(0f, 1f)

        if (flameIn > 0f) {
            drawCircle(
                Brush.radialGradient(listOf(gold.copy(alpha = (if (alive) glow else 0.5f) * flameIn), Color.Transparent),
                    center = Offset(12f * k, 11f * k), radius = 11f * k),
                radius = 11f * k, center = Offset(12f * k, 11f * k),
            )
        }
        scale(k, k, pivot = Offset.Zero) {
            LogoPaths.laurel.forEachIndexed { i, p ->

                val start = (i / n.toFloat()) * 0.7f
                val f = ((reveal - start) / 0.3f).coerceIn(0f, 1f)
                if (f > 0f) {
                    if (i >= 2) drawPath(p, gold.copy(alpha = 0.22f * f), style = Fill)
                    drawPath(trimmed(p, f), gold, style = Stroke(1.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            if (flameIn > 0f) {
                val s = 0.45f * flameIn * (if (alive) breathe else 1f)
                translate(12f, 15.5f) {
                    rotate(if (alive) sway else 0f, pivot = Offset.Zero) {
                        scale(s, s, pivot = Offset.Zero) {
                            translate(-12f, -17.4f) {
                                drawPath(LogoPaths.flame, Brush.verticalGradient(listOf(Palette.GoldSoft, gold, Palette.Terracotta), 2f, 20f))
                                drawPath(LogoPaths.flame, gold, style = Stroke(1.2f, join = StrokeJoin.Round))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AnimatedLogo(size: Dp, modifier: Modifier = Modifier, durationMs: Int = 1600, onDone: () -> Unit = {}) {
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        reveal.animateTo(1f, tween(durationMs, easing = FastOutSlowInEasing))
        onDone()
    }
    CaelisLogo(size, modifier, reveal = reveal.value)
}

@Composable
fun ThinkingDots(modifier: Modifier = Modifier, color: Color = Palette.Gold) {
    val inf = rememberInfiniteTransition(label = "dots")
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { i ->
            val t by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(900, delayMillis = i * 150, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "d$i")
            Box(
                Modifier.size(7.dp).scale(0.7f + 0.5f * t).alpha(0.35f + 0.65f * t)
                    .background(color, CircleShape)
            )
        }
    }
}
