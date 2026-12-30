package com.stoicstrides.exercitium.ui.glass

import com.stoicstrides.exercitium.ui.theme.ColorRole
import androidx.compose.ui.platform.LocalWindowInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.stoicstrides.exercitium.data.settings.CandyPattern
import com.stoicstrides.exercitium.data.settings.ThemeFamily
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.ExColors
import com.stoicstrides.exercitium.ui.theme.LocalPattern
import com.stoicstrides.exercitium.ui.theme.gold
import com.stoicstrides.exercitium.ui.theme.patternBrush
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The theme's colours, changed only where glass needs it: quieter words a little stronger, and white on the accent.
 * A colour the person picked themselves ([chosen]) is left exactly as they picked it.
 */
fun ExColors.forGlass(chosen: Set<ColorRole> = emptySet()): ExColors = copy(
    onAccent = Color.White,
    textMuted = if (ColorRole.TEXT_MUTED in chosen) textMuted else lerp(textMuted, text, if (isDark) 0.35f else 0.6f),
    icon = if (ColorRole.ICON in chosen) icon else lerp(icon, text, 0.5f),
)

/**
 * Everything in [content] can be glass, over a background made for it. The page is built the same way
 * whether [on] or not, so switching it never loses your place.
 */
@Composable
fun GlassHouse(on: Boolean, content: @Composable () -> Unit) {
    val c = Ex.colors
    val family = Ex.family
    val pattern = LocalPattern.current
    val density = LocalDensity.current.density
    val window = LocalWindowInfo.current.containerSize
    var measured by remember { mutableStateOf(IntSize.Zero) }
    // The window's size does for the very first picture, so nothing flashes up plain.
    val size = if (measured == IntSize.Zero) window else measured
    val room = if (!on || !glassPossible || size == IntSize.Zero) null else {
        remember(c, family, pattern, density, size) {
            GlassRoom.create(backdrop(c, family, pattern, size.width.coerceIn(1, 4096), size.height.coerceIn(1, 4096), density), c.isDark)
        }
    }
    if (room != null && !Ex.reducedMotion) Tilt(room)
    Box(Modifier.fillMaxSize().onSizeChanged { measured = it }) {
        CompositionLocalProvider(LocalGlass provides room, content)
    }
}

/**
 * Turns the light as the phone is tilted. A phone lying still reports nothing worth drawing, so a still
 * page stays still. Needs no permission.
 */
@Composable
private fun Tilt(room: GlassRoom) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var goal by remember(room) { mutableStateOf(GlassRoom.SUN) }
    DisposableEffect(room, lifecycle) {
        val sensors = context.getSystemService(SensorManager::class.java)
        val gravity = sensors?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val x = -0.5524f + (e.values[0] / 9.81f).coerceIn(-1f, 1f) * 0.9f
                val y = -0.8336f + ((e.values[1] / 9.81f).coerceIn(-1f, 1f) - 0.7f) * 0.5f
                val l = hypot(x, y).coerceAtLeast(0.01f)
                val to = Offset(x / l, y / l)
                // Hands shake. Only a real turn is worth drawing everything again for.
                if (abs(to.x - goal.x) + abs(to.y - goal.y) > 0.07f) goal = to
            }

            override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
        }
        var listening = false
        fun listen(yes: Boolean) {
            if (yes == listening || gravity == null) return
            listening = yes
            if (yes) sensors.registerListener(listener, gravity, SensorManager.SENSOR_DELAY_UI) else sensors.unregisterListener(listener)
        }
        val watch = LifecycleEventObserver { _, _ -> listen(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
        lifecycle.addObserver(watch)
        onDispose {
            lifecycle.removeObserver(watch)
            listen(false)
        }
    }
    LaunchedEffect(room, goal) {
        while (abs(goal.x - room.sun.x) + abs(goal.y - room.sun.y) > 0.004f) {
            withFrameNanos { room.sun = room.sun + (goal - room.sun) * 0.12f }
        }
    }
}

/** What the glass has behind it: soft light in the theme's own colours, with something fine drawn on it to bend. */
fun backdrop(c: ExColors, family: ThemeFamily, pattern: CandyPattern, w: Int, h: Int, density: Float): Bitmap {
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val candy = family == ThemeFamily.CANDY_PINK
    val gold = c.gold(family)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    val base = if (candy && !c.isDark) lerp(c.background, c.accent, 0.14f) else if (c.isDark) lerp(c.background, Color.Black, 0.28f) else c.background
    canvas.drawColor(base.toArgb())
    fun light(x: Float, y: Float, r: Float, colour: Color, strength: Float) {
        val a = lerp(base, colour, strength)
        paint.shader = RadialGradient(
            x * w, y * h, r * h, intArrayOf(a.toArgb(), a.copy(alpha = 0.45f).toArgb(), a.copy(alpha = 0f).toArgb()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null
    }
    if (candy) {
        light(0f, 0.04f, 0.42f, c.accent, if (c.isDark) 0.40f else 0.26f)
        light(1f, 0.28f, 0.40f, gold, if (c.isDark) 0.16f else 0.52f)
        light(0f, 0.72f, 0.40f, c.accent, if (c.isDark) 0.30f else 0.20f)
        light(1f, 0.92f, 0.42f, c.accent, if (c.isDark) 0.42f else 0.32f)
        // Her own pattern, printed in white (or in light, when it's dark).
        val ink = if (c.isDark) c.accent.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.5f)
        val print = patternBrush(pattern, c, density, ink) as ShaderBrush
        paint.shader = print.createShader(androidx.compose.ui.geometry.Size(w.toFloat(), h.toFloat()))
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null
        return bmp
    }
    if (family == ThemeFamily.ABYSS) {
        val sea = if (c.isDark) Color(0xFF2B8FA6) else Color(0xFF63C4D2)
        light(0.5f, -0.06f, 0.62f, sea, if (c.isDark) 0.62f else 0.60f)
        light(0.95f, 0.46f, 0.36f, lerp(sea, Color(0xFF2E5FB8), 0.4f), if (c.isDark) 0.40f else 0.24f)
        light(0.05f, 0.84f, 0.40f, sea, if (c.isDark) 0.34f else 0.30f)
        // Shafts of light coming down, and what drifts through them.
        val shaft = android.graphics.Path()
        for ((x, wide) in listOf(0.10f to 0.05f, 0.34f to 0.09f, 0.66f to 0.06f, 0.86f to 0.10f)) {
            shaft.reset()
            shaft.moveTo(x * w, 0f)
            shaft.lineTo((x + wide) * w, 0f)
            shaft.lineTo((x + wide * 2.6f - 0.12f) * w, h * 0.8f)
            shaft.lineTo((x - wide * 0.8f - 0.12f) * w, h * 0.8f)
            shaft.close()
            paint.shader = android.graphics.LinearGradient(0f, 0f, 0f, h * 0.8f, Color.White.copy(alpha = if (c.isDark) 0.10f else 0.34f).toArgb(), Color.White.copy(alpha = 0f).toArgb(), Shader.TileMode.CLAMP)
            canvas.drawPath(shaft, paint)
        }
        paint.shader = null
        val rnd = kotlin.random.Random(11)
        repeat(70) {
            paint.color = Color.White.copy(alpha = (if (c.isDark) 0.08f else 0.3f) + rnd.nextFloat() * 0.22f).toArgb()
            canvas.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * h, density * (0.5f + rnd.nextFloat() * 1.3f), paint)
        }
        return bmp
    }
    if (family == ThemeFamily.RIBBON) {
        light(0f, 0.08f, 0.44f, c.accent, if (c.isDark) 0.34f else 0.22f)
        light(1f, 0.36f, 0.42f, if (c.isDark) Color(0xFFB9688C) else Color.White, if (c.isDark) 0.32f else 0.75f)
        light(0.1f, 0.80f, 0.42f, Color(0xFFFFB9A0), if (c.isDark) 0.16f else 0.42f)
        light(1f, 0.98f, 0.36f, c.accent, if (c.isDark) 0.36f else 0.22f)
        // Long bands of satin crossing behind everything.
        val shine = if (c.isDark) 0.10f else 0.40f
        for ((y, wide) in listOf(0.13f to 0.030f, 0.40f to 0.045f, 0.67f to 0.028f, 0.90f to 0.040f)) {
            val band = android.graphics.Path().apply {
                moveTo(-0.05f * w, y * h)
                cubicTo(0.3f * w, (y - 0.09f) * h, 0.6f * w, (y + 0.10f) * h, 1.05f * w, (y - 0.02f) * h)
                lineTo(1.05f * w, (y - 0.02f + wide) * h)
                cubicTo(0.6f * w, (y + 0.10f + wide) * h, 0.3f * w, (y - 0.09f + wide) * h, -0.05f * w, (y + wide) * h)
                close()
            }
            paint.shader = android.graphics.LinearGradient(
                0f, (y - 0.05f) * h, 0f, (y + 0.07f + wide) * h,
                intArrayOf(Color.White.copy(alpha = shine).toArgb(), lerp(c.accent, Color.White, 0.6f).copy(alpha = shine * 0.7f).toArgb(), Color.White.copy(alpha = shine * 0.8f).toArgb()), null, Shader.TileMode.CLAMP,
            )
            canvas.drawPath(band, paint)
        }
        paint.shader = null
        return bmp
    }
    val lamp = Color(0xFFB8701F)
    light(0.02f, 0.05f, 0.42f, lamp, if (c.isDark) 0.52f else 0.26f)
    light(1f, 0.34f, 0.38f, c.accent, if (c.isDark) 0.46f else 0.20f)
    light(0.04f, 0.77f, 0.38f, lamp, if (c.isDark) 0.44f else 0.24f)
    light(0.92f, 0.96f, 0.38f, c.accent, if (c.isDark) 0.40f else 0.18f)
    // One gilt ring from an old star chart, marked off in degrees.
    val x0 = 0.85f * w
    val y0 = 0.39f * h
    val r0 = 0.735f * w
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 0.9f * density
    paint.color = (if (c.isDark) Color(0xFFDEB260) else Color(0xFF9A6A1C)).copy(alpha = 0.30f).toArgb()
    for (r in listOf(r0, r0 * 1.018f, r0 * 1.46f)) canvas.drawCircle(x0, y0, r, paint)
    for (i in 0 until 240) {
        val a = i * PI / 120
        val from = r0 * 1.018f
        val to = r0 * if (i % 5 == 0) 1.052f else 1.035f
        canvas.drawLine(x0 + cos(a).toFloat() * from, y0 + sin(a).toFloat() * from, x0 + cos(a).toFloat() * to, y0 + sin(a).toFloat() * to, paint)
    }
    paint.style = Paint.Style.FILL
    // Lamps, out of focus. Kept to the edges, clear of the words.
    val violet = lerp(c.accent, Color.White, 0.1f)
    listOf(
        Lamp(0.02f, 0.165f, 0.08f, true), Lamp(0.96f, 0.15f, 0.078f, false), Lamp(0.03f, 0.50f, 0.066f, true), Lamp(0.97f, 0.52f, 0.057f, false),
        Lamp(0.13f, 0.815f, 0.085f, true), Lamp(0.84f, 0.79f, 0.067f, false), Lamp(0.40f, 0.955f, 0.066f, true), Lamp(0.68f, 0.925f, 0.044f, true),
    ).forEach { l ->
        val col = if (l.warm) Color(0xFFFFB45A) else violet
        val k = if (c.isDark) 0.34f else 0.22f
        paint.shader = RadialGradient(
            l.x * w, l.y * h, l.r * w,
            intArrayOf(col.copy(alpha = k * 0.6f).toArgb(), col.copy(alpha = k * 0.8f).toArgb(), col.copy(alpha = k).toArgb(), col.copy(alpha = 0f).toArgb()),
            floatArrayOf(0f, 0.78f, 0.9f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(l.x * w, l.y * h, l.r * w, paint)
    }
    return bmp
}

private class Lamp(val x: Float, val y: Float, val r: Float, val warm: Boolean)
