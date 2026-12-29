package com.stoicstrides.exercitium.ui.fx

import android.graphics.RuntimeShader
import android.os.Build
import android.view.RoundedCorner
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.stoicstrides.exercitium.data.settings.ThemeFamily
import com.stoicstrides.exercitium.timers.Countdown
import com.stoicstrides.exercitium.timers.CountdownKind
import com.stoicstrides.exercitium.timers.TimerMath
import com.stoicstrides.exercitium.ui.theme.ExColors
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.gold
import kotlin.math.ceil
import kotlin.math.exp
import kotlinx.coroutines.delay

/** Lets any screen set off the light round the edge. */
@Stable
class Fx {
    var flares by mutableIntStateOf(0)
        private set

    /** A quick flare from the bottom of the screen, as when a set is saved. */
    fun flare() {
        flares++
    }
}

val LocalFx = staticCompositionLocalOf { Fx() }

/** How the light looks at one moment. Lengths are in dp. */
class GlowFrame(
    /** How far round the edge the light reaches, from 0 at the bottom middle to 1 at the top. */
    val front: Float,
    val power: Float,
    /** Extra light at the travelling tip. */
    val head: Float = 0f,
    /** A bloom at the bottom, where it starts. */
    val burst: Float = 0f,
    val thick: Float = 30f,
    /** A wash over the whole screen. */
    val flash: Float = 0f,
)

/** Light that hugs the edge of the screen, drawn by the graphics chip. Needs Android 13; older phones simply go without. */
class Glow private constructor(private val shader: RuntimeShader?, private val corner: Float) {
    fun draw(scope: DrawScope, frame: GlowFrame, time: Float, colors: List<Color>, edgeOnly: Boolean = false) {
        val s = shader ?: return
        if (Build.VERSION.SDK_INT >= 33) scope.paint(s, frame, time, colors, edgeOnly)
    }

    @RequiresApi(33)
    private fun DrawScope.paint(s: RuntimeShader, f: GlowFrame, time: Float, colors: List<Color>, edgeOnly: Boolean) {
        if (size.minDimension <= 0f) return
        val thick = f.thick.dp.toPx()
        s.setFloatUniform("size", size.width, size.height)
        s.setFloatUniform("radius", corner.coerceAtLeast(8.dp.toPx()))
        s.setFloatUniform("time", time)
        s.setFloatUniform("thick", thick)
        s.setFloatUniform("front", f.front)
        s.setFloatUniform("power", f.power)
        s.setFloatUniform("head", f.head)
        s.setFloatUniform("burst", f.burst)
        s.setFloatUniform("flash", f.flash.coerceIn(0f, 1f))
        colors.forEachIndexed { i, c -> s.setFloatUniform("c$i", floatArrayOf(c.red, c.green, c.blue, 1f)) }
        // A new brush each time, so Compose notices that the shader's values have changed.
        val b = ShaderBrush(s)
        if (edgeOnly) {
            // Only the strips that can be lit, which is far less work for something that's on for minutes.
            val band = (thick * 4.4f + corner * 0.3f).coerceAtMost(size.minDimension / 2)
            drawRect(b, Offset.Zero, Size(size.width, band))
            drawRect(b, Offset(0f, size.height - band), Size(size.width, band))
            drawRect(b, Offset(0f, band), Size(band, size.height - 2 * band))
            drawRect(b, Offset(size.width - band, band), Size(band, size.height - 2 * band))
        } else {
            drawRect(b)
        }
    }

    companion object {
        fun create(view: View): Glow {
            val corner = runCatching {
                view.rootWindowInsets?.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius?.toFloat()
            }.getOrNull() ?: (36f * view.resources.displayMetrics.density)
            val shader = if (Build.VERSION.SDK_INT >= 33) runCatching { RuntimeShader(SHADER) }.getOrNull() else null
            return Glow(shader, corner)
        }
    }
}

/** Colours for light over the app's own pages. */
fun ExColors.pageGlow(family: ThemeFamily): List<Color> = if (family == ThemeFamily.ABYSS) {
    listOf(accent, lerp(accent, Color(0xFF2F7FA0), 0.6f), lerp(accent, Color.White, 0.4f), lerp(accent, Color(0xFF3FBFA8), 0.5f))
} else if (family == ThemeFamily.RIBBON) {
    listOf(accent, lerp(accent, Color.White, 0.45f), Color(0xFFFFC9A8), lerp(accent, Color(0xFFFF9BC4), 0.5f))
} else if (family == ThemeFamily.CANDY_PINK) {
    listOf(accent, lerp(accent, Color.White, 0.35f), Color(0xFFFFA62B), lerp(accent, Color(0xFFFF7AE0), 0.4f))
} else {
    listOf(accent, Color(0xFFFFD56A), lerp(accent, Color.Black, 0.22f), lerp(accent, Color.White, 0.38f))
}

/** Colours for light over a celebration's own backdrop. */
fun ExColors.showGlow(family: ThemeFamily): List<Color> = if (family == ThemeFamily.ABYSS) {
    listOf(Color(0xFF8FE6EE), Color(0xFF3F9FC0), Color(0xFFD8FBFF), Color(0xFF52CDB6))
} else if (family.soft) {
    listOf(Color.White, gold(family), lerp(accent, Color.White, 0.6f), Color(0xFFFF9BEA))
} else {
    listOf(lerp(accent, Color.White, 0.12f), Color(0xFFFFD56A), lerp(accent, Color.Black, 0.12f), Color(0xFFFFB347))
}

/** The flare as a set is saved, [t] seconds in. */
fun flareAt(t: Float) = GlowFrame(
    front = 0.62f * easeOut(seg(t, 0f, 0.55f)),
    power = 1.1f * (1 - seg(t, 0.35f, 0.9f)),
    head = 1 - seg(t, 0.4f, 0.7f),
    burst = 1 - seg(t, 0f, 0.5f),
)

/** The slim light that drains as a rest runs down. [pulse] wakes it for each of the last three seconds. */
fun restAt(left: Float, total: Float): GlowFrame {
    val reach = if (left > 3f) 0.34f + 0.66f * ((left - 3f) / (total - 3f).coerceAtLeast(1f)) else left / 3f * 0.34f + 0.02f
    val pulse = if (left in 0f..3.05f) exp(-(ceil(left) - left) * 5f) else 0f
    return GlowFrame(front = reach * 1.04f, power = 0.48f + pulse * 0.65f, head = 0.3f, thick = 10f + pulse * 14f)
}

internal fun seg(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
internal fun easeOut(x: Float) = 1f - (1f - x) * (1f - x) * (1f - x)
internal fun fade(t: Float, rate: Float) = if (t < 0f) 0f else exp(-t * rate)

/** The light over the workout: the flare, and the rest running down. Never takes touches. */
@Composable
fun WorkoutLight(fx: Fx, countdown: Countdown?, flareOn: Boolean, restOn: Boolean, modifier: Modifier = Modifier) {
    val reduced = Ex.reducedMotion
    if (reduced) return
    val view = LocalView.current
    val glow = remember(view) { Glow.create(view) }
    val colors = Ex.colors.pageGlow(Ex.family)
    var time by remember { mutableFloatStateOf(0f) }
    var flareAge by remember { mutableFloatStateOf(-1f) }

    LaunchedEffect(fx.flares) {
        if (fx.flares == 0 || !flareOn) return@LaunchedEffect
        val start = withFrameNanos { it }
        flareAge = 0f
        while (flareAge < 1f) withFrameNanos {
            flareAge = (it - start) / 1e9f
            time = (it / 1_000_000L % 1_000_000L) / 1000f
        }
        flareAge = -1f
    }

    val rest = countdown?.takeIf { it.kind == CountdownKind.REST }
    var left by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(rest, restOn) {
        if (rest == null || !restOn) return@LaunchedEffect
        while (true) {
            // It hardly moves, so 30 pictures a second is plenty until the last few seconds.
            if (left > 4f && rest.running) delay(33) else if (!rest.running) delay(250)
            withFrameNanos {
                left = TimerMath.remainingMs(rest, System.currentTimeMillis()) / 1000f
                time = (it / 1_000_000L % 1_000_000L) / 1000f
            }
        }
    }
    // "Go": the rest ran out rather than being skipped.
    var resting by remember { mutableStateOf<Countdown?>(null) }
    LaunchedEffect(rest) {
        val before = resting
        resting = rest
        val end = before?.endAt
        if (rest == null && end != null && System.currentTimeMillis() >= end - 400) fx.flare()
    }

    Canvas(modifier.fillMaxSize()) {
        if (rest != null && restOn) glow.draw(this, restAt(left, rest.totalMs / 1000f), time, colors, edgeOnly = true)
        if (flareAge in 0f..0.95f && flareOn) glow.draw(this, flareAt(flareAge), time, colors)
    }
}

/**
 * Written for both themes; the colours arrive from outside. "arc" is how far round a point is, from 0
 * in the middle of the bottom edge to 1 in the middle of the top.
 */
internal const val SHADER = """
uniform float2 size;
uniform float radius;
uniform float time;
uniform float thick;
uniform float front;
uniform float power;
uniform float head;
uniform float burst;
uniform float flash;
uniform float4 c0;
uniform float4 c1;
uniform float4 c2;
uniform float4 c3;

float edge(float2 p) {
    float2 q = abs(p - size * 0.5) - (size * 0.5 - radius);
    return radius - length(max(q, 0.0)) - min(max(q.x, q.y), 0.0);
}

float arc(float2 p) {
    float hw = size.x * 0.5;
    float x = abs(p.x - hw);
    float r = min(hw, radius + thick * 1.6);
    float right = hw - x;
    float below = size.y - p.y;
    float d;
    if (right < r && p.y < r) {
        d = hw - r + atan(x - (hw - r), max(r - p.y, 0.001)) / 1.5708 * 2.0 * r;
    } else if (right < r && below < r) {
        d = hw + size.y - r + atan(r - below, max(x - (hw - r), 0.001)) / 1.5708 * 2.0 * r;
    } else if (p.y <= right && p.y <= below) {
        d = x;
    } else if (below <= right) {
        d = hw + size.y + hw - x;
    } else {
        d = hw + p.y;
    }
    return d / (size.x + size.y);
}

half3 paint(float k) {
    k = fract(k) * 4.0;
    half3 a = half3(k < 1.0 ? c0.rgb : k < 2.0 ? c1.rgb : k < 3.0 ? c2.rgb : c3.rgb);
    half3 b = half3(k < 1.0 ? c1.rgb : k < 2.0 ? c2.rgb : k < 3.0 ? c3.rgb : c0.rgb);
    return mix(a, b, half(smoothstep(0.0, 1.0, fract(k))));
}

half4 main(float2 q) {
    float2 p = float2(q.x, size.y - q.y);
    float d = max(edge(p), 0.0);
    float s = arc(p);
    float an = atan(p.y - size.y * 0.5, p.x - size.x * 0.5);
    float wave = 1.0 + 0.20 * sin(an * 5.0 - time * 3.1) + 0.14 * sin(an * 3.0 + time * 2.3);
    float t = thick * wave;
    // Never so small that it could underflow, which can draw a hairline on some renderers.
    float n = min(d / (t * 0.34), 6.0);
    float core = exp(-n * n);
    float halo = exp(-min(d / (t * 0.95), 30.0));
    float lit = 1.0 - smoothstep(front - 0.05, front + 0.05, s);
    float tip = exp(-min(abs(s - front) * 22.0, 30.0)) * head;
    float a = (core * 0.85 + halo * 0.62) * lit * power + (core * 0.6 + halo * 0.9) * tip;
    a *= 1.0 - smoothstep(t * 1.6, t * 4.2, d);
    float2 c = (p - float2(size.x * 0.5, 0.0)) / size.x;
    a += exp(-min(dot(c, c) * mix(26.0, 5.0, burst), 30.0)) * burst * 0.95;
    a += (fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453) - 0.5) * 0.012 * min(a * 8.0, 1.0);
    a = clamp(a, 0.0, 1.0);
    half3 col = paint(an / 6.28318 - time * 0.09);
    col = mix(col, half3(1.0), half(clamp(core * 0.45 * min(power, 1.0) * lit + tip * core * 0.4, 0.0, 1.0)));
    half4 o = half4(col * half(a), half(a));
    half4 f = half4(mix(half3(1.0), half3(c1.rgb), 0.35) * half(flash), half(flash));
    return f + o * (1.0 - f.a);
}
"""
