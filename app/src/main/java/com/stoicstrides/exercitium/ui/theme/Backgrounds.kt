package com.stoicstrides.exercitium.ui.theme

import com.stoicstrides.exercitium.ui.scene.snow
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import com.stoicstrides.exercitium.data.settings.CandyPattern
import com.stoicstrides.exercitium.data.settings.ThemeFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * The page background: plain colour plus, for Candy pink, a tiny fabric-print pattern and,
 * for Dark academia, a faint paper grain (and a soft vignette in dark mode).
 * All artwork is drawn here in code; nothing is copied from elsewhere.
 */
fun Modifier.screenBackground(): Modifier = composed {
    val c = Ex.colors
    val family = Ex.family
    val pattern = LocalPattern.current
    val density = LocalDensity.current.density
    val room = com.stoicstrides.exercitium.ui.glass.LocalGlass.current
    if (room != null) {
        val picture = remember(room) { room.backdrop.asImageBitmap() }
        return@composed drawBehind { drawImage(picture) }
    }
    val brush = remember(family, pattern, c, density) {
        when (family) {
            ThemeFamily.CANDY_PINK -> patternBrush(pattern, c, density)
            ThemeFamily.DARK_ACADEMIA -> grainBrush(c, density)
            // Light from the surface, a long way up.
            ThemeFamily.ABYSS -> Brush.verticalGradient(
                0f to (if (c.isDark) Color(0xFF1B5566).copy(alpha = 0.62f) else Color.White.copy(alpha = 0.8f)),
                0.45f to (if (c.isDark) Color(0xFF0E3340).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.2f)),
                1f to (if (c.isDark) Color.Transparent else c.accent.copy(alpha = 0.10f)),
            )
            // Folds of satin, just barely.
            ThemeFamily.RIBBON -> (if (c.isDark) c.accent.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.55f)).let { shine ->
                Brush.linearGradient(
                    0f to Color.Transparent, 0.16f to shine, 0.30f to Color.Transparent, 0.46f to c.accent.copy(alpha = 0.035f), 0.62f to shine, 0.80f to Color.Transparent, 1f to c.accent.copy(alpha = 0.05f),
                    start = androidx.compose.ui.geometry.Offset.Zero, end = androidx.compose.ui.geometry.Offset(420f * density, 860f * density),
                )
            }
        }
    }
    drawBehind {
        drawRect(c.background)
        drawRect(brush)
        if (family == ThemeFamily.ABYSS) snow(c, 0f, 46)
        if (family == ThemeFamily.DARK_ACADEMIA && c.isDark) {
            drawRect(
                Brush.radialGradient(
                    0.55f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.28f),
                    center = center,
                    radius = size.maxDimension * 0.75f,
                ),
            )
        }
    }
}

private fun shader(bitmap: Bitmap) = ShaderBrush(ImageShader(bitmap.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))

/** Faint specks, like the grain of old paper. */
private fun grainBrush(c: ExColors, density: Float): Brush {
    val size = (96 * density).toInt().coerceAtLeast(64)
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val rnd = Random(7)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    repeat(size * size / 90) {
        val light = rnd.nextBoolean()
        val base = if (light) Color.White else Color.Black
        val alpha = if (c.isDark) rnd.nextFloat() * 0.05f else rnd.nextFloat() * 0.04f
        paint.color = base.copy(alpha = alpha).toArgb()
        canvas.drawCircle(rnd.nextFloat() * size, rnd.nextFloat() * size, density * (0.4f + rnd.nextFloat() * 0.6f), paint)
    }
    return shader(bmp)
}

/** Draws one small tile of the chosen pattern, so it repeats like printed fabric. */
fun patternBrush(pattern: CandyPattern, c: ExColors, density: Float, inkOver: Color? = null): Brush {
    val tileDp = if (pattern == CandyPattern.GINGHAM) 14f else 26f
    val size = (tileDp * density).toInt().coerceAtLeast(16)
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val ink = (inkOver ?: if (c.isDark) c.accent.copy(alpha = 0.13f) else c.outline.copy(alpha = 0.30f)).toArgb()
    val accent2 = (if (c.isDark) c.selection.copy(alpha = 0.12f) else c.selection.copy(alpha = 0.45f)).toArgb()
    val leaf = (if (c.isDark) Color(0xFF8FD3A0).copy(alpha = 0.12f) else Color(0xFF7CC08A).copy(alpha = 0.35f)).toArgb()
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; style = Paint.Style.FILL }
    val s = size.toFloat()
    val m = s * 0.32f // motif size
    // Two motifs per tile, staggered, so the print reads as dense but even.
    val spots = listOf(s * 0.25f to s * 0.25f, s * 0.75f to s * 0.75f)

    when (pattern) {
        CandyPattern.POLKA_DOTS -> spots.forEach { (x, y) -> canvas.drawCircle(x, y, m * 0.32f, fill) }
        CandyPattern.BUBBLES -> {
            val ring = Paint(fill).apply { style = Paint.Style.STROKE; strokeWidth = m * 0.09f }
            spots.forEachIndexed { i, (x, y) ->
                val r = m * if (i == 0) 0.42f else 0.3f
                canvas.drawCircle(x, y, r, ring)
                canvas.drawCircle(x - r * 0.35f, y - r * 0.35f, r * 0.16f, fill)
            }
        }
        CandyPattern.HEARTS -> spots.forEach { (x, y) -> canvas.drawPath(heart(x, y, m), fill) }
        CandyPattern.STARS -> spots.forEachIndexed { i, (x, y) -> canvas.drawPath(star(x, y, m * if (i == 0) 0.55f else 0.4f), fill) }
        CandyPattern.CLOUDS -> spots.forEach { (x, y) -> canvas.drawPath(cloud(x, y, m), fill) }
        CandyPattern.BOWS -> spots.forEach { (x, y) -> canvas.drawPath(bow(x, y, m), fill) }
        CandyPattern.GARDEN -> {
            val (fx, fy) = spots[0]
            for (k in 0 until 5) {
                val a = k * 2 * PI / 5 - PI / 2
                canvas.drawCircle(fx + cos(a).toFloat() * m * 0.24f, fy + sin(a).toFloat() * m * 0.24f, m * 0.16f, fill)
            }
            canvas.drawCircle(fx, fy, m * 0.11f, Paint(fill).apply { color = accent2 })
            val (lx, ly) = spots[1]
            canvas.save()
            canvas.rotate(-35f, lx, ly)
            canvas.drawOval(RectF(lx - m * 0.3f, ly - m * 0.13f, lx + m * 0.3f, ly + m * 0.13f), Paint(fill).apply { color = leaf })
            canvas.restore()
        }
        CandyPattern.GINGHAM -> {
            val band = Paint().apply { color = ink }
            canvas.drawRect(0f, 0f, s, s / 2, band)
            canvas.drawRect(0f, 0f, s / 2, s, band)
        }
    }
    return shader(bmp)
}

private fun heart(cx: Float, cy: Float, s: Float) = Path().apply {
    moveTo(cx, cy + 0.34f * s)
    cubicTo(cx - 0.62f * s, cy - 0.06f * s, cx - 0.3f * s, cy - 0.56f * s, cx, cy - 0.2f * s)
    cubicTo(cx + 0.3f * s, cy - 0.56f * s, cx + 0.62f * s, cy - 0.06f * s, cx, cy + 0.34f * s)
    close()
}

private fun star(cx: Float, cy: Float, r: Float) = Path().apply {
    for (i in 0 until 10) {
        val radius = if (i % 2 == 0) r else r * 0.45f
        val a = i * PI / 5 - PI / 2
        val x = cx + cos(a).toFloat() * radius
        val y = cy + sin(a).toFloat() * radius
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun cloud(cx: Float, cy: Float, s: Float) = Path().apply {
    addCircle(cx - 0.24f * s, cy + 0.04f * s, 0.2f * s, Path.Direction.CW)
    addCircle(cx, cy - 0.1f * s, 0.26f * s, Path.Direction.CW)
    addCircle(cx + 0.25f * s, cy + 0.04f * s, 0.2f * s, Path.Direction.CW)
    addRoundRect(RectF(cx - 0.44f * s, cy, cx + 0.45f * s, cy + 0.24f * s), 0.12f * s, 0.12f * s, Path.Direction.CW)
}

private fun bow(cx: Float, cy: Float, s: Float) = Path().apply {
    // left loop
    moveTo(cx, cy)
    cubicTo(cx - 0.2f * s, cy - 0.4f * s, cx - 0.55f * s, cy - 0.3f * s, cx - 0.5f * s, cy)
    cubicTo(cx - 0.55f * s, cy + 0.3f * s, cx - 0.2f * s, cy + 0.4f * s, cx, cy)
    // right loop
    cubicTo(cx + 0.2f * s, cy - 0.4f * s, cx + 0.55f * s, cy - 0.3f * s, cx + 0.5f * s, cy)
    cubicTo(cx + 0.55f * s, cy + 0.3f * s, cx + 0.2f * s, cy + 0.4f * s, cx, cy)
    close()
    // tails
    moveTo(cx - 0.05f * s, cy + 0.05f * s)
    lineTo(cx - 0.22f * s, cy + 0.45f * s)
    lineTo(cx - 0.08f * s, cy + 0.38f * s)
    close()
    moveTo(cx + 0.05f * s, cy + 0.05f * s)
    lineTo(cx + 0.22f * s, cy + 0.45f * s)
    lineTo(cx + 0.08f * s, cy + 0.38f * s)
    close()
    addCircle(cx, cy, 0.1f * s, Path.Direction.CW)
}

/** For Settings: a small square swatch of each pattern. */
@Composable
fun rememberPatternBrush(pattern: CandyPattern): Brush {
    val c = Ex.colors
    val density = LocalDensity.current.density
    return remember(pattern, c, density) { patternBrush(pattern, c, density) }
}
