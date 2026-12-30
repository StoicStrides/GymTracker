package com.stoicstrides.exercitium.ui.components

import com.stoicstrides.exercitium.ui.fx.Stamp
import com.stoicstrides.exercitium.ui.scene.risingLights
import com.stoicstrides.exercitium.ui.scene.bigBow
import com.stoicstrides.exercitium.ui.scene.Satin
import com.stoicstrides.exercitium.ui.fx.drop
import com.stoicstrides.exercitium.ui.glass.plate
import com.stoicstrides.exercitium.ui.glass.Pane
import com.stoicstrides.exercitium.ui.glass.LocalGlass
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import com.stoicstrides.exercitium.data.settings.CelebrationStyle
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.Buzz
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val DURATION_MS = 2600

/**
 * A full-screen celebration: particles drawn from one timeline, with a title card that springs in.
 * Tap anywhere to close it early. With reduced motion it is just the card, fading in and out.
 */
@Composable
fun CelebrationOverlay(style: CelebrationStyle, title: String, detail: String?, onDone: () -> Unit) {
    val c = Ex.colors
    val reduced = Ex.reducedMotion
    val glassy = LocalGlass.current != null
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        Buzz.sequence(
            (0 until 7).map { Buzz.Hit(it * 0.06f, 8 + it * 3, 0.35f + it * 0.07f) } + listOf(Buzz.Hit(0.5f, 110), Buzz.Hit(0.72f, 40, 0.6f)),
        )
        t.animateTo(1f, tween(if (reduced) 1600 else DURATION_MS, easing = LinearEasing))
        onDone()
    }
    val parts = remember(style) { Particles(style) }
    val satin = remember(c) { Satin(c) }
    val gold = Color(0xFFD4AF37)
    val palette = listOf(c.accent, c.selection, c.outline, Color.White, gold)

    Box(
        Modifier
            .fillMaxSize()
            .background(c.background.copy(alpha = 0.35f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDone),
        contentAlignment = Alignment.Center,
    ) {
        if (!reduced) {
            Canvas(Modifier.fillMaxSize()) { 
                val fade = if (t.value > 0.82f) (1f - t.value) / 0.18f else 1f
                when (style) {
                    CelebrationStyle.SURFACING -> risingLights(t.value, c, fade)
                    CelebrationStyle.BIG_BOW -> bigBow(t.value, satin, fade)
                    else -> draw(style, parts, t.value, palette, c.text, gold, glassy)
                }
            }
        }
        // The card springs in quickly and fades at the end.
        val p = t.value
        val appear = min(1f, p / 0.12f)
        val pop = if (reduced) 1f else 0.6f + 0.4f * appear + 0.08f * sin(appear * PI.toFloat())
        val fade = if (p > 0.85f) (1f - p) / 0.15f else appear
        Column(
            Modifier
                .graphicsLayer {
                    scaleX = pop
                    scaleY = pop
                    alpha = fade.coerceIn(0f, 1f)
                }
                .plate(Ex.shapes.card, c.surfaceRaised, Pane.CARD, if (glassy) null else c.accent, Ex.shapes.cardBorder)
                .padding(horizontal = 28.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = Ex.type.display.copy(fontSize = 30.sp, lineHeight = 36.sp), color = c.text, textAlign = TextAlign.Center)
            if (detail != null) Text(detail, style = Ex.type.title, color = c.accent, textAlign = TextAlign.Center)
        }
    }
}

/** Fixed random values per particle, so each frame is just a function of time. */
private class Particles(style: CelebrationStyle) {
    val rnd = Random(style.ordinal * 31 + 7)
    val n = when (style) {
        CelebrationStyle.CONFETTI -> 110
        CelebrationStyle.GILDED_SEAL -> 46
        CelebrationStyle.SPARKLES -> 60
        CelebrationStyle.BUBBLES -> 34
        CelebrationStyle.HEART_BURST -> 28
        CelebrationStyle.CONSTELLATION -> 14
        CelebrationStyle.INK_BLOOM -> 12
        CelebrationStyle.STACK_DROP, CelebrationStyle.TOTAL_LIFTED, CelebrationStyle.OFF, CelebrationStyle.SURFACING, CelebrationStyle.BIG_BOW -> 0
    }
    val a = FloatArray(n) { rnd.nextFloat() }
    val b = FloatArray(n) { rnd.nextFloat() }
    val d = FloatArray(n) { rnd.nextFloat() }
    val e = FloatArray(n) { rnd.nextFloat() }
}

private fun DrawScope.draw(style: CelebrationStyle, p: Particles, t: Float, palette: List<Color>, ink: Color, gold: Color, glassy: Boolean) {
    val w = size.width
    val h = size.height
    val cx = w / 2
    val cy = h / 2
    val unit = min(w, h)
    val endFade = if (t > 0.8f) (1f - t) / 0.2f else 1f
    when (style) {
        CelebrationStyle.CONFETTI -> for (i in 0 until p.n) {
            // Burst up and out from the middle, then fall with gravity while spinning.
            val ang = (-PI / 2 + (p.a[i] - 0.5f) * PI * 1.3).toFloat()
            val speed = 0.9f + p.b[i] * 0.9f
            val x = cx + cos(ang) * speed * unit * t * 0.9f
            val y = cy + sin(ang) * speed * unit * t * 0.9f + 1.6f * unit * t * t
            if (glassy) {
                val fall = sin(ang) * speed * 0.9f + 3.2f * t
                drop(Offset(x, y), unit * (0.011f + p.e[i] * 0.013f), palette[i % 4], endFade, cos(ang) * speed * 400f, fall * 400f)
            } else rotate(degrees = 720f * t * (p.d[i] - 0.5f) * 2, pivot = Offset(x, y)) {
                drawRect(palette[i % 4].copy(alpha = endFade), Offset(x - 6f, y - 3f), Size(12f + p.e[i] * 8f, 7f))
            }
        }
        CelebrationStyle.HEART_BURST -> {
            val ring = t.coerceAtMost(0.5f) / 0.5f
            drawCircle(palette[0].copy(alpha = (1f - ring) * 0.5f), radius = unit * 0.5f * ring, center = Offset(cx, cy), style = Stroke(8f))
            for (i in 0 until p.n) {
                val ang = (i.toFloat() / p.n) * 2 * PI.toFloat() + p.a[i] * 0.3f
                val dist = unit * (0.12f + 0.45f * easeOut(t)) * (0.7f + p.b[i] * 0.5f)
                val s = unit * 0.045f * (0.6f + p.d[i]) * (if (t < 0.15f) t / 0.15f else 1f)
                with(HEART) { stamp(Offset(cx + cos(ang) * dist, cy + sin(ang) * dist), s, palette[i % 2], endFade) }
            }
        }
        CelebrationStyle.SPARKLES -> for (i in 0 until p.n) {
            val start = p.a[i] * 0.6f
            val local = ((t - start) / 0.4f).coerceIn(0f, 1f)
            if (local <= 0f) continue
            val twinkle = sin(local * PI.toFloat())
            val x = p.b[i] * w
            val y = p.d[i] * h * 0.9f + local * unit * 0.08f
            with(SPARKLE) { stamp(Offset(x, y), unit * 0.035f * (0.5f + p.e[i]) * twinkle, palette[(i % 3) + if (i % 5 == 0) 1 else 0], twinkle * endFade) }
        }
        CelebrationStyle.BUBBLES -> for (i in 0 until p.n) {
            val start = p.a[i] * 0.45f
            val local = ((t - start) / 0.55f).coerceIn(0f, 1f)
            if (local <= 0f) continue
            val popAt = 0.75f + p.e[i] * 0.2f
            val r = unit * 0.03f * (0.6f + p.d[i])
            val x = p.b[i] * w + sin(local * 9f + i) * unit * 0.02f
            val y = h * (1.05f - local * 0.85f)
            if (local < popAt) {
                if (glassy) drop(Offset(x, y), r, palette[i % 3], 0.95f) else {
                    drawCircle(palette[i % 3].copy(alpha = 0.7f), radius = r, center = Offset(x, y), style = Stroke(5f))
                    drawCircle(Color.White.copy(alpha = 0.7f), radius = r * 0.25f, center = Offset(x - r * 0.35f, y - r * 0.35f))
                }
            } else {
                val q = (local - popAt) / (1f - popAt)
                drawCircle(palette[i % 3].copy(alpha = 1f - q), radius = r * (1f + q * 1.2f), center = Offset(x, y), style = Stroke(3f * (1f - q) + 1f))
            }
        }
        CelebrationStyle.GILDED_SEAL -> {
            // The seal stamps down, then gold flecks fly out.
            val stamp = (t / 0.22f).coerceIn(0f, 1f)
            val scale = 2.4f - 1.4f * easeOut(stamp) + if (stamp >= 1f) 0.05f * sin((t - 0.22f) * 30f) * (1f - t) else 0f
            val r = unit * 0.2f * scale
            drawPath(seal(cx, cy - unit * 0.32f, r), gold.copy(alpha = (0.4f + 0.6f * stamp) * endFade))
            drawCircle(ink.copy(alpha = 0.25f * endFade), radius = r * 0.62f, center = Offset(cx, cy - unit * 0.32f), style = Stroke(3f))
            if (t > 0.2f) {
                val q = (t - 0.2f) / 0.8f
                for (i in 0 until p.n) {
                    val ang = p.a[i] * 2 * PI.toFloat()
                    val sp = 0.35f + p.b[i] * 0.5f
                    val x = cx + cos(ang) * sp * unit * q
                    val y = cy - unit * 0.32f + sin(ang) * sp * unit * q + 0.9f * unit * q * q
                    if (glassy) drop(Offset(x, y), 5f + p.d[i] * 9f, gold, (1f - q) * endFade) else drawCircle(gold.copy(alpha = (1f - q) * endFade), radius = 3f + p.d[i] * 5f, center = Offset(x, y))
                }
            }
        }
        CelebrationStyle.CONSTELLATION -> {
            // Stars light up one by one round a ring and are joined into a laurel-like circle.
            val pts = (0 until p.n).map { i ->
                val ang = (i.toFloat() / p.n) * 2 * PI.toFloat() - PI.toFloat() / 2
                val rr = unit * (0.34f + (p.a[i] - 0.5f) * 0.06f)
                Offset(cx + cos(ang) * rr, cy + sin(ang) * rr)
            }
            val shown = (t / 0.7f * p.n).coerceAtMost(p.n.toFloat())
            for (i in 0 until p.n) {
                if (i + 1 < shown) {
                    drawLine(gold.copy(alpha = 0.6f * endFade), pts[i], pts[(i + 1) % p.n], strokeWidth = 3f)
                }
                if (i < shown) {
                    val tw = 0.8f + 0.2f * sin(t * 20f + i)
                    with(SPARKLE) { stamp(pts[i], unit * 0.03f * tw, gold, endFade) }
                }
            }
        }
        // These draw themselves (see ui/fx and ui/scene), and Off draws nothing.
        CelebrationStyle.STACK_DROP, CelebrationStyle.TOTAL_LIFTED, CelebrationStyle.OFF, CelebrationStyle.SURFACING, CelebrationStyle.BIG_BOW -> Unit
        CelebrationStyle.INK_BLOOM -> for (i in 0 until p.n) {
            // Drops of ink spread out and soften, like ink in water.
            val ang = (i.toFloat() / p.n) * 2 * PI.toFloat() + p.a[i]
            val q = easeOut((t * 1.2f).coerceAtMost(1f))
            val dist = unit * 0.22f * q * (0.6f + p.b[i] * 0.6f)
            drawCircle(
                palette[0].copy(alpha = (0.35f * (1f - t * 0.7f)).coerceAtLeast(0f)),
                radius = unit * (0.05f + 0.16f * q) * (0.6f + p.d[i] * 0.6f),
                center = Offset(cx + cos(ang) * dist, cy + sin(ang) * dist),
            )
        }
    }
}

private fun easeOut(x: Float) = 1f - (1f - x) * (1f - x)

private val HEART = Stamp(1.1f) { heart(0f, 0f, it) }
private val SPARKLE = Stamp(1.02f) { sparkle(0f, 0f, it) }

private fun heart(cx: Float, cy: Float, s: Float) = Path().apply {
    moveTo(cx, cy + 0.34f * s * 2)
    cubicTo(cx - 1.24f * s, cy - 0.12f * s, cx - 0.6f * s, cy - 1.12f * s, cx, cy - 0.4f * s)
    cubicTo(cx + 0.6f * s, cy - 1.12f * s, cx + 1.24f * s, cy - 0.12f * s, cx, cy + 0.68f * s)
    close()
}

private fun sparkle(cx: Float, cy: Float, r: Float) = Path().apply {
    moveTo(cx, cy - r)
    quadraticTo(cx + r * 0.15f, cy - r * 0.15f, cx + r, cy)
    quadraticTo(cx + r * 0.15f, cy + r * 0.15f, cx, cy + r)
    quadraticTo(cx - r * 0.15f, cy + r * 0.15f, cx - r, cy)
    quadraticTo(cx - r * 0.15f, cy - r * 0.15f, cx, cy - r)
    close()
}

/** A wax-seal outline: a circle with soft scalloped edges. */
private fun seal(cx: Float, cy: Float, r: Float) = Path().apply {
    val bumps = 16
    for (k in 0..bumps * 8) {
        val ang = k.toFloat() / (bumps * 8) * 2 * PI.toFloat()
        val rr = r * (1f + 0.06f * cos(ang * bumps))
        val x = cx + cos(ang) * rr
        val y = cy + sin(ang) * rr
        if (k == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}
