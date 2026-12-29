package com.stoicstrides.exercitium.ui.scene

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.Canvas as Easel
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.stoicstrides.exercitium.data.settings.ThemeFamily
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.ExColors
import kotlin.math.PI
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

// The things that live in Abyss and Ribbon. All of it is drawn here; nothing is copied from elsewhere.

/** Whether things in a theme move by themselves. Off with effects off, or with the phone's animations off. */
val LocalAlive = staticCompositionLocalOf { true }

/**
 * Seconds going by, for things that drift, pulse and sway. About 30 steps a second, which is plenty
 * for slow movement and half the work. Stands still when things aren't to move by themselves.
 */
@Composable
fun rememberSway(on: Boolean = true): FloatState {
    val t = remember { mutableFloatStateOf(0f) }
    val alive = LocalAlive.current && on
    LaunchedEffect(alive) {
        var last = 0L
        while (alive) {
            // Asleep in between, so a fast screen isn't kept busy.
            delay(26)
            withFrameNanos { now ->
                if (last != 0L) t.floatValue = (t.floatValue + ((now - last) / 1e9f).coerceIn(0f, 0.1f)) % 3600f
                last = now
            }
        }
    }
    return t
}

// ---- Abyss

/** The same scattered numbers every time, from 0 to 1. */
private fun scatter(i: Int, salt: Int): Float {
    val x = sin(i * 127.1f + salt * 311.7f) * 43758.547f
    return x - kotlin.math.floor(x)
}

/** Specks sinking through the water. [sink] moves them past quicker, as if you were going down. */
fun DrawScope.snow(c: ExColors, t: Float, n: Int, sink: Float = 0f, strength: Float = 1f) {
    val ink = if (c.isDark) Color(0xFFA0D2DA) else Color.White
    for (i in 0 until n) {
        val near = 0.4f + 0.6f * scatter(i, 3)
        val y = ((scatter(i, 2) + (t * 0.009f - sink * 0.35f) * near) % 1f + 1f) % 1f
        val x = scatter(i, 1) * size.width + sin(t * 0.4f + i) * 5.dp.toPx()
        drawCircle(ink, (0.5f + 0.8f * near).dp.toPx(), Offset(x, y * size.height), (if (c.isDark) 0.08f + 0.20f * near else 0.30f + 0.45f * near) * strength)
    }
}

/**
 * A jellyfish, its bell centred on [at]. [s] is the size of its bell in pixels, and [glow] how brightly
 * it's lit, from 0 to 1. It pulses faster as it brightens.
 */
fun DrawScope.jelly(at: Offset, s: Float, t: Float, glow: Float, c: ExColors, alpha: Float = 1f, seed: Int = 0) {
    val light = if (c.isDark) Color(0xFF60D6E2) else lerp(c.accent, Color(0xFF39B7C9), 0.4f)
    val pale = if (c.isDark) Color(0xFFDDFAFF) else Color(0xFF1A8CA0)
    val beat = t * (1.5f + glow * 1.4f) + seed * 1.9f
    val pulse = sin(beat)
    val rx = s * (0.5f - 0.06f * pulse)
    val ry = s * (0.45f + 0.05f * pulse)
    val halo = s * (1.7f + 0.8f * glow)
    drawCircle(
        Brush.radialGradient(
            0f to light.copy(alpha = (0.26f + 0.34f * glow) * alpha), 0.4f to light.copy(alpha = (0.09f + 0.10f * glow) * alpha), 1f to light.copy(alpha = 0f),
            center = at, radius = halo,
        ),
        halo, at,
    )
    // What trails behind it.
    val line = Path()
    for (i in 0 until 9) {
        val ox = (i / 8f - 0.5f) * rx * 1.7f
        val len = s * (1.05f + 0.75f * scatter(i, 5))
        line.reset()
        for (k in 0..10) {
            val v = k / 10f
            val x = at.x + ox * (1f - v * 0.35f) + sin(beat * 0.8f - v * 5f + i * 0.8f) * s * 0.14f * v
            val y = at.y + s * 0.07f + v * len
            if (k == 0) line.moveTo(x, y) else line.lineTo(x, y)
        }
        drawPath(
            line,
            Brush.verticalGradient(0f to pale.copy(alpha = (0.62f + 0.2f * glow) * alpha), 1f to pale.copy(alpha = 0f), startY = at.y, endY = at.y + len * 1.05f),
            style = Stroke((if (i % 4 == 1) 0.034f else 0.018f) * s, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
    val base = at.y + s * 0.1f
    val bell = Path().apply {
        moveTo(at.x - rx, base)
        cubicTo(at.x - rx, at.y - ry * 1.25f, at.x + rx, at.y - ry * 1.25f, at.x + rx, base)
        for (k in 0 until 6) {
            val x = at.x + rx - (k + 1) * rx / 3
            quadraticTo(x + rx / 6, base + s * 0.11f, x, base)
        }
        close()
    }
    drawPath(
        bell,
        Brush.radialGradient(
            0f to lerp(pale, Color.White, if (c.isDark) 0.55f else 0.85f).copy(alpha = 0.9f * alpha), 0.5f to light.copy(alpha = 0.55f * alpha), 1f to light.copy(alpha = 0.22f * alpha),
            center = Offset(at.x, at.y - s * 0.14f), radius = s * 0.6f,
        ),
    )
    drawPath(bell, pale.copy(alpha = 0.85f * alpha), style = Stroke(s * 0.024f, join = StrokeJoin.Round))
    for (v in floatArrayOf(-0.55f, -0.2f, 0.2f, 0.55f)) {
        line.reset()
        line.moveTo(at.x + rx * v, base - s * 0.02f)
        line.quadraticTo(at.x + rx * v * 0.9f, at.y - ry * 0.5f, at.x + rx * v * 0.25f, at.y - ry * 0.82f)
        drawPath(line, pale.copy(alpha = 0.34f * alpha), style = Stroke(s * 0.017f, cap = StrokeCap.Round))
    }
}

/** A bubble: a bright rim, and the light on its shoulder. */
fun DrawScope.bubble(at: Offset, r: Float, colour: Color, alpha: Float) {
    if (r <= 0f || alpha <= 0f) return
    drawCircle(colour, r, at, alpha * 0.16f)
    drawCircle(colour, r, at, alpha * 0.85f, style = Stroke((r * 0.16f).coerceAtLeast(1.dp.toPx())))
    drawCircle(Color.White, r * 0.2f, at - Offset(r * 0.36f, r * 0.38f), alpha * 0.9f)
}

/**
 * Water standing in a round window: [level] is how full it is. [rock] tips the surface, and [t] keeps
 * it rippling, with bubbles on their way up.
 */
fun DrawScope.water(mid: Offset, r: Float, level: Float, rock: Float, t: Float, colour: Color, c: ExColors, busy: Float) {
    if (level < 0.002f) return
    val round = Path().apply { addOval(androidx.compose.ui.geometry.Rect(mid, r)) }
    val top = mid.y + r - 2 * r * level.coerceAtMost(1f)
    val full = level >= 0.999f
    val strength = if (c.isDark) 0.30f else 0.26f
    drawContext.canvas.save()
    drawContext.canvas.clipPath(round)
    val surface = Path()
    val n = 24
    for (k in 0..n) {
        val u = k / n.toFloat()
        val x = mid.x - r + 2 * r * u
        val y = if (full) mid.y - r - 4 else top + (sin(u * 7f + t * 1.7f) * 1.6f + sin(u * 11f - t * 1.1f) * 1.1f).dp.toPx() + (u - 0.5f) * rock * r * 0.5f
        if (k == 0) surface.moveTo(x, y) else surface.lineTo(x, y)
    }
    val body = Path().apply {
        addPath(surface)
        lineTo(mid.x + r, mid.y + r)
        lineTo(mid.x - r, mid.y + r)
        close()
    }
    drawPath(body, Brush.verticalGradient(0f to colour.copy(alpha = strength), 1f to colour.copy(alpha = strength * 0.35f), startY = top, endY = mid.y + r))
    if (!full) drawPath(surface, colour.copy(alpha = 0.8f), style = Stroke(1.4.dp.toPx()))
    for (i in 0 until 9) {
        val speed = 0.05f + 0.07f * scatter(i, 8)
        val up = (scatter(i, 7) + t * speed * (1f + busy)) % 1f
        val y = mid.y + r - (mid.y + r - top) * up
        val x = mid.x + (scatter(i, 9) - 0.5f) * r * 1.5f + sin(t * 1.3f + i) * 3.dp.toPx()
        bubble(Offset(x, y), (1.6f + 2.4f * scatter(i, 4)).dp.toPx(), colour, 0.55f * sin(up * PI.toFloat()))
    }
    drawContext.canvas.restore()
}

// ---- Ribbon

/** Satin in the theme's own colour: where it turns away, where it lies flat, and where the light catches it. */
class Satin(c: ExColors) {
    val deep = if (c.isDark) lerp(c.accent, Color(0xFF6E1F43), 0.42f) else lerp(c.accent, Color(0xFFFFC4D6), 0.42f)
    val flat = if (c.isDark) lerp(c.accent, Color(0xFFB04A78), 0.22f) else lerp(c.accent, Color(0xFFFFC4D6), 0.72f)
    val lit = if (c.isDark) lerp(c.accent, Color.White, 0.34f) else lerp(c.accent, Color(0xFFFFE9F0), 0.90f)
    val under = if (c.isDark) lerp(c.accent, Color(0xFF4A1430), 0.62f) else lerp(c.accent, Color(0xFFFFC4D6), 0.20f)

    fun across(from: Offset, to: Offset) = Brush.linearGradient(0f to deep, 0.35f to lit, 0.62f to flat, 1f to deep, start = from, end = to)
}

/** A pearl. */
fun DrawScope.pearl(at: Offset, r: Float, alpha: Float = 1f) {
    if (r <= 0f || alpha <= 0f) return
    drawCircle(Color(0xFF8A3E5E), r, at + Offset(0f, r * 0.16f), alpha * 0.20f)
    drawCircle(
        Brush.radialGradient(0f to Color.White, 0.5f to Color(0xFFFDF3F2), 0.82f to Color(0xFFEBD3DA), 1f to Color(0xFFD3AEBC), center = at - Offset(r * 0.32f, r * 0.38f), radius = r * 1.45f),
        r, at, alpha,
    )
}

/**
 * A bow, its knot at [at]. [s] is how far each loop reaches. [open] is how much of it is tied, from
 * loose ends to a full bow, and it breathes a little with [t].
 */
fun DrawScope.bow(at: Offset, s: Float, open: Float, t: Float, satin: Satin, alpha: Float = 1f, tails: Float = 1f) {
    if (alpha <= 0f) return
    val k = open.coerceIn(0f, 1.12f)
    fun side(x: Float, y: Float, dir: Int) = Offset(at.x + dir * x * s, at.y + y * s)
    if (tails > 0f) for (dir in intArrayOf(-1, 1)) {
        val v = (0.45f + 0.55f * k) * tails
        val sway = sin(t * 1.5f + dir) * 0.05f
        val p = Path()
        fun q(x: Float, y: Float) = side(x, y, dir)
        p.moveTo(at.x, at.y)
        q(0.27f, 0.30f * v).let { a -> q(0.31f + sway, 0.64f * v).let { b -> q(0.60f + sway, 1.0f * v).let { e -> p.cubicTo(a.x, a.y, b.x, b.y, e.x, e.y) } } }
        q(0.51f + sway, 0.95f * v).let { p.lineTo(it.x, it.y) }
        q(0.41f + sway, 1.11f * v).let { p.lineTo(it.x, it.y) }
        q(0.15f, 0.76f * v).let { a -> q(0.10f, 0.35f * v).let { b -> q(-0.04f, 0f).let { e -> p.cubicTo(a.x, a.y, b.x, b.y, e.x, e.y) } } }
        p.close()
        drawPath(p, satin.across(at, side(0.8f, 0.9f, dir)), alpha)
    }
    for (dir in intArrayOf(-1, 1)) {
        val w = k
        val h = 0.46f * k + 0.02f
        val br = sin(t * 1.3f + dir) * 0.02f * k
        fun q(x: Float, y: Float) = side(x, y, dir)
        fun Path.curve(a: Offset, b: Offset, e: Offset) = cubicTo(a.x, a.y, b.x, b.y, e.x, e.y)
        // The inside of the loop, then the loop itself across the front.
        drawPath(
            Path().apply {
                moveTo(at.x, at.y)
                curve(q(w * 0.4f, -h * 1.2f), q(w * 1.05f, -h * 1.15f + br), q(w, 0.02f + br))
                curve(q(w * 0.95f, h + br), q(w * 0.4f, h * 0.75f), at)
                close()
            },
            satin.under, alpha,
        )
        drawPath(
            Path().apply {
                moveTo(at.x, at.y)
                curve(q(w * 0.4f, -h * 1.2f), q(w * 1.05f, -h * 1.15f + br), q(w, 0.02f + br))
                curve(q(w * 0.82f, -h * 0.42f + br), q(w * 0.45f, -h * 0.2f), at + Offset(0f, 0.03f * s))
                close()
            },
            satin.across(q(0f, -h), q(w, h * 0.6f)), alpha,
        )
        drawPath(
            Path().apply {
                q(0.10f * k, -0.05f * k).let { moveTo(it.x, it.y) }
                curve(q(w * 0.42f, -h * 0.95f), q(w * 0.9f, -h * 0.95f + br), q(w * 0.93f, -0.04f + br))
            },
            Color.White, alpha * 0.55f, style = Stroke((0.011f * s).coerceAtLeast(1f), cap = StrokeCap.Round),
        )
    }
    val kw = 0.27f * s
    val kh = 0.29f * s
    drawRoundRect(
        satin.across(at - Offset(kw * 0.6f, kh * 0.4f), at + Offset(kw * 0.6f, kh * 0.6f)), Offset(at.x - kw / 2, at.y - kh / 2), Size(kw, kh),
        androidx.compose.ui.geometry.CornerRadius(kw * 0.36f), alpha,
    )
}

/**
 * Small bows, painted as a picture first and then shown. Drawn straight by the graphics chip, dozens of small
 * overlapping curves a frame were enough to bring down Android 16's emulator.
 */
class BowPainter {
    // Two, taken in turn, so one is never being painted while it's still being shown.
    private val sheets = arrayOfNulls<ImageBitmap>(2)
    private var turn = 0
    private var last: List<Any>? = null
    private val scope = CanvasDrawScope()

    fun DrawScope.paint(at: Offset, s: Float, open: Float, t: Float, satin: Satin, tails: Float = 1f) {
        if (s < 1f) return
        val w = ceil(s * 2.5f).toInt() + 2
        val h = ceil(s * 2.1f).toInt() + 2
        val knot = Offset(w / 2f, s * 0.8f + 1f)
        val want = listOf<Any>(w, h, open, t, satin, tails)
        if (want != last) {
            turn = 1 - turn
            val sheet = sheets[turn]?.takeIf { it.width == w && it.height == h } ?: ImageBitmap(w, h).also { sheets[turn] = it }
            val canvas = Easel(sheet)
            canvas.nativeCanvas.drawColor(android.graphics.Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
            scope.draw(this, layoutDirection, canvas, Size(w.toFloat(), h.toFloat())) { bow(knot, s, open, t, satin, tails = tails) }
            last = want
        }
        drawImage(sheets[turn]!!, at - knot)
    }
}

/** A length of ribbon hanging from [top] to [bottom]. [sway] is how far it swings at the end. Gives where the end is. */
fun DrawScope.hanging(x: Float, top: Float, bottom: Float, width: Float, sway: Float, t: Float, speed: Float, satin: Satin): Offset {
    fun at(y: Float) = x + sin(t * speed - (y - top) / 80.dp.toPx()) * sway * ((y - top) / (bottom - top).coerceAtLeast(1f)).coerceIn(0f, 1f)
    val path = Path()
    val steps = 24
    for (k in 0..steps) {
        val y = top + (bottom - top) * k / steps
        if (k == 0) path.moveTo(at(y), y) else path.lineTo(at(y), y)
    }
    drawPath(path, satin.across(Offset(x - width, 0f), Offset(x + width, 0f)), style = Stroke(width, cap = StrokeCap.Butt, join = StrokeJoin.Round))
    drawContext.canvas.save()
    drawContext.transform.translate(-width * 0.28f, 0f)
    drawPath(path, Color.White, 0.6f, style = Stroke(1.dp.toPx(), join = StrokeJoin.Round))
    drawContext.canvas.restore()
    return Offset(at(bottom), bottom)
}

/** The ring's filled part as satin wound round it: the light comes and goes as it turns. */
fun DrawScope.satinArc(mid: Offset, radius: Float, width: Float, part: Float, satin: Satin, colour: Color? = null) {
    if (part <= 0.002f) return
    val box = Size(radius * 2, radius * 2)
    val corner = mid - Offset(radius, radius)
    val deep = colour?.let { lerp(it, Color.Black, 0.16f) } ?: satin.deep
    val lit = colour?.let { lerp(it, Color.White, 0.55f) } ?: satin.lit
    val flat = colour ?: satin.flat
    val folds = 9
    val stops = Array(folds * 3 + 1) { i ->
        i / (folds * 3f) to when (i % 3) { 0 -> deep; 1 -> lit; else -> flat }
    }
    drawArc(Brush.sweepGradient(*stops, center = mid), -90f, 360f * part.coerceAtMost(1f), false, corner, box, style = Stroke(width, cap = StrokeCap.Round))
    val inner = radius + width * 0.26f
    drawArc(Color.White.copy(alpha = 0.55f), -90f, 360f * part.coerceAtMost(1f), false, mid - Offset(inner, inner), Size(inner * 2, inner * 2), style = Stroke(1.dp.toPx(), cap = StrokeCap.Round))
}

// ---- Small touches

/** The mark under a page's title. */
@Composable
fun SceneOrnament(modifier: Modifier = Modifier) {
    val c = Ex.colors
    if (Ex.family == ThemeFamily.RIBBON) {
        val satin = remember(c) { Satin(c) }
        val painter = remember { BowPainter() }
        Row(modifier) {
            Canvas(Modifier.padding(vertical = 3.dp).width(76.dp).height(18.dp)) {
                val y = size.height * 0.42f
                drawLine(c.outline, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                with(painter) { paint(Offset(size.width / 2, y), 13.dp.toPx(), 1f, 0f, satin, tails = 0.7f) }
            }
        }
    } else {
        Canvas(modifier.padding(vertical = 4.dp).width(76.dp).height(8.dp)) {
            val p = Path()
            for (k in 0..38) {
                val u = k / 38f
                val y = size.height / 2 + sin(u * 4 * PI.toFloat()) * 2.dp.toPx() * (1f - abs(u - 0.5f))
                if (k == 0) p.moveTo(0f, y) else p.lineTo(size.width * u, y)
            }
            drawPath(p, Brush.horizontalGradient(0f to c.accent, 1f to c.accent.copy(alpha = 0f)), style = Stroke(1.3.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

/** A gym day: a light in the water, or a little bow tied under the date. */
fun DrawScope.gymDay(family: ThemeFamily, c: ExColors, satin: Satin?, painter: BowPainter) {
    val r = size.minDimension / 2
    if (family == ThemeFamily.ABYSS) {
        val light = if (c.isDark) c.accent else lerp(c.accent, Color(0xFF39B7C9), 0.35f)
        drawCircle(Brush.radialGradient(0f to light.copy(alpha = if (c.isDark) 0.52f else 0.42f), 0.55f to light.copy(alpha = 0.22f), 1f to light.copy(alpha = 0f), center = center, radius = r * 1.3f), r * 1.3f)
        drawCircle(light, r * 0.78f, alpha = 0.9f, style = Stroke(1.2.dp.toPx()))
    } else {
        drawCircle(c.accentSoft, r * 0.96f)
        if (satin != null) with(painter) { paint(Offset(center.x, center.y + r * 0.72f), r * 0.44f, 1f, 0f, satin, tails = 0.55f) }
    }
}

/** Lights rising out of the deep, for Abyss's celebration. [q] runs from 0 to 1. */
fun DrawScope.risingLights(q: Float, c: ExColors, fade: Float) {
    for (i in 0 until 26) {
        val up = q * (0.9f + 0.7f * scatter(i, 21)) * 1.5f - scatter(i, 22) * 0.5f
        val at = Offset(scatter(i, 23) * size.width + sin(q * 9f + i) * 8.dp.toPx(), size.height * (1.05f - up))
        bubble(at, (3f + 7f * scatter(i, 24)).dp.toPx(), c.accent, fade * 0.8f)
    }
    for (i in 0 until 8) {
        val s = (34f + 56f * scatter(i, 11)).dp.toPx()
        val rise = q * (1.0f + 0.55f * scatter(i, 12)) * 1.45f - scatter(i, 13) * 0.32f
        // They come up in surges, one with every pulse.
        val surge = sin(q * 26f + i * 1.9f) * 0.012f
        val at = Offset(size.width * ((i + 0.5f) / 8f + (scatter(i, 14) - 0.5f) * 0.1f) + sin(q * 5f + i) * 12.dp.toPx(), size.height * (1.15f - rise + surge))
        jelly(at, s, q * 5f, 0.9f, c, fade * (0.55f + 0.45f * scatter(i, 15)), seed = i)
    }
}

/** A great bow that ties itself and lets go a shower of pearls. */
fun DrawScope.bigBow(q: Float, satin: Satin, fade: Float) {
    val at = Offset(size.width / 2, size.height * 0.27f)
    val s = minOf(size.width * 0.40f, 210.dp.toPx())
    // Ribbons run in from both sides, then it's pulled tight with a spring.
    val run = (q / 0.16f).coerceIn(0f, 1f)
    val easy = 1f - (1f - run) * (1f - run)
    val w = 15.dp.toPx()
    for (dir in intArrayOf(-1, 1)) {
        val edge = if (dir < 0) 0f else size.width
        val p = Path().apply {
            moveTo(edge, at.y - 26.dp.toPx())
            val x = edge + (at.x - edge) * easy
            quadraticTo((edge + x) / 2, at.y + (18f * sin(q * 14f) * (1f - q)).dp.toPx(), x, at.y)
        }
        drawPath(p, satin.across(Offset(0f, at.y - w), Offset(0f, at.y + w)), fade, style = Stroke(w))
    }
    val tie = ((q - 0.14f) / 0.18f).coerceAtLeast(0f)
    if (tie > 0f) {
        val open = if (tie < 1f) 1f - (1f - tie) * (1f - tie) else 1f + 0.1f * sin((tie - 1f) * 7f) * kotlin.math.exp(-(tie - 1f) * 2.2f)
        bow(at, s, open, q * 5f, satin, fade)
    }
    val since = q - 0.3f
    if (since > 0f) for (i in 0 until 38) {
        val a = -PI.toFloat() / 2 + (scatter(i, 31) - 0.5f) * 3.6f
        val v = (0.35f + 0.6f * scatter(i, 32)) * size.width
        val x = at.x + cos(a) * v * since * 1.7f
        val y = at.y + sin(a) * v * since * 1.7f + size.height * 1.5f * since * since
        pearl(Offset(x, y), (4f + 6f * scatter(i, 33)).dp.toPx(), fade)
    }
}
