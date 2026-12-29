package com.stoicstrides.exercitium.ui.fx

import com.stoicstrides.exercitium.ui.glass.glass
import com.stoicstrides.exercitium.ui.glass.Pane
import com.stoicstrides.exercitium.ui.glass.LocalGlass
import com.stoicstrides.exercitium.ui.glass.GlassRoom
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.geometry.RoundRect
import com.stoicstrides.exercitium.data.settings.ThemeFamily
import com.stoicstrides.exercitium.domain.PlateDrop
import com.stoicstrides.exercitium.ui.theme.Buzz
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.gold
import com.stoicstrides.exercitium.ui.theme.onGold
import com.stoicstrides.exercitium.ui.theme.screenBackground
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** The two celebrations made for the workout itself. Tap anywhere to close either early. */

private class Plate(val label: TextLayoutResult, val y: Float, val h: Float, val lands: Float, val top: Boolean)

/** Every plate already beaten crashes down in turn, then the new best lands on top in gold. */
@Composable
fun StackDrop(drop: PlateDrop, detail: String, onDone: () -> Unit) {
    val c = Ex.colors
    val room = LocalGlass.current
    val family = Ex.family
    val candy = family.soft
    val view = LocalView.current
    val glow = remember(view) { Glow.create(view) }
    val measurer = rememberTextMeasurer()
    val number = Ex.type.number
    val done by rememberUpdatedState(onDone)
    val dark = if (c.isDark) c.background else c.text
    val backdrop = if (candy) lerp(if (c.isDark) c.background else c.accent, Color.Black, 0.2f) else lerp(dark, Color.Black, 0.6f)
    val ink = if (candy) Color.White else Color(0xFFFFF3D6)
    val gold = c.gold(family)
    val lights = c.showGlow(family)
    val shades = if (candy) listOf(0.45f, 0.65f, 0.32f).map { lerp(c.accent, Color.White, it) } else listOf(c.accentSoft, lerp(c.accentSoft, Color.Black, 0.14f), lerp(c.accentSoft, Color.White, 0.06f))
    val plateText = if (family == ThemeFamily.CANDY_PINK) c.onSelection else if (candy) Color(0xFF4A1A2E) else c.text
    val sparks = remember { Sparks(family, if (family == ThemeFamily.ABYSS) listOf(Color.White, c.accent, lerp(c.accent, Color.White, 0.5f), gold) else if (candy) listOf(Color.White, gold, lerp(c.accent, Color.White, 0.45f), c.accent) else listOf(gold, Color(0xFFFFE7A0), c.accent, Color(0xFFEADBC0)), room != null) }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = "Personal best. ${drop.best}. $detail"
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { done() },
    ) {
        val wide = maxWidth.value
        val tall = maxHeight.value
        val labels = remember(drop) { (drop.beaten + drop.best) }
        val plates = remember(drop, tall) {
            val n = labels.size
            val small = ((tall - 330f) / 7.6f).coerceIn(30f, 54f)
            var y = tall - 18f
            var at = 0.42f
            var gap = 0.21f
            labels.mapIndexed { i, text ->
                val top = i == n - 1
                val h = if (top) (small * 1.9f).coerceAtMost(104f) else small
                if (top) at += 0.42f
                y -= h
                val p = Plate(measurer.measure(text, number.copy(fontSize = (h * if (top) 0.5f else 0.48f).sp, lineHeight = (h * 0.6f).sp), maxLines = 1, softWrap = false), y, h, at, top)
                y -= 5f
                at += gap
                gap *= 0.88f
                p
            }
        }
        val hit = plates.last().lands
        val out = hit + 2.15f
        val end = hit + 2.9f
        var t by remember { mutableFloatStateOf(0f) }

        LaunchedEffect(drop) {
            Buzz.sequence(
                listOf(Buzz.Hit(0f, 18, 0.5f)) +
                    plates.dropLast(1).mapIndexed { i, p -> Buzz.Hit(p.lands, 18 + i * 4, 0.55f + i * 0.06f) } +
                    listOf(Buzz.Hit(hit, 150), Buzz.Hit(hit + 0.24f, 55, 0.7f), Buzz.Hit(hit + 0.4f, 28, 0.5f), Buzz.Hit(hit + 1f, 36, 0.7f), Buzz.Hit(hit + 1.14f, 22, 0.5f)),
            )
            val start = withFrameNanos { it }
            var last = start
            var landed = 0
            while (t < end) withFrameNanos { now ->
                t = (now - start) / 1e9f
                while (landed < plates.size && plates[landed].lands <= t) {
                    val p = plates[landed++]
                    sparks.dust(wide * 0.09f, wide * 0.91f, p.y + p.h - 4f, if (candy) Color.White else Color(0xFFB5A083))
                    if (p.top) sparks.burst(34, wide / 2, p.y + 20f, 500f, -PI.toFloat() / 2, 2.7f)
                }
                sparks.step(((now - last) / 1e9f).coerceIn(0f, 0.034f))
                last = now
            }
            done()
        }
        DisposableEffect(Unit) { onDispose { Buzz.stopAll() } }

        Box(Modifier.fillMaxSize().graphicsLayer { alpha = minOf(seg(t, 0f, 0.2f), 1 - seg(t, hit + 2.4f, end)) }.then(if (room != null) Modifier.screenBackground().background(backdrop.copy(alpha = 0.5f)) else Modifier.background(backdrop)))
        Canvas(
            Modifier.fillMaxSize().graphicsLayer {
                val s = jolt(t - hit, 14f) + plates.dropLast(1).sumOf { jolt(t - it.lands, 2.6f).toDouble() }.toFloat()
                translationY = s * density
                translationX = s * 0.45f * density
            },
        ) {
            val since = t - hit
            if (since >= 0f) {
                val beat = fade(since - 1f, 6f)
                glow.draw(
                    this,
                    GlowFrame(
                        front = seg(since, 0f, 0.42f) * 1.06f,
                        power = (0.78f + 0.6f * fade(since, 3f) + beat * 0.45f) * (1 - seg(since, 2.1f, 2.6f)),
                        head = 1 - seg(since, 0.3f, 0.6f),
                        thick = 28f + beat * 9f,
                        flash = 0.52f * fade(since, 5.5f),
                    ),
                    t,
                    lights,
                )
            }
            plates.forEachIndexed { i, p -> drawPlate(room, p, i, plates, t, hit, out, candy || room != null, if (p.top) gold else if (room != null) c.accent else shades[i % 3], if (p.top) c.onGold(family) else if (room != null) c.onAccent else plateText) }
            with(sparks) { draw() }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 40.dp)
                .graphicsLayer {
                    val s = t - hit
                    alpha = if (s < 0f) 0f else minOf(seg(s, 0f, 0.1f), 1 - seg(s, 2.2f, 2.6f))
                    val k = slam(s, 1.9f, candy)
                    scaleX = k
                    scaleY = k
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Personal best", style = Ex.type.display.copy(fontSize = 46.sp, lineHeight = 52.sp), color = ink, textAlign = TextAlign.Center)
            Text(detail, style = Ex.type.title, color = ink.copy(alpha = 0.85f), textAlign = TextAlign.Center)
        }
    }
}

private fun DrawScope.drawPlate(room: GlassRoom?, p: Plate, i: Int, all: List<Plate>, t: Float, hit: Float, out: Float, candy: Boolean, fill: Color, text: Color) {
    // Falling with real gravity, so it's quickest as it lands.
    val s = (t - p.lands + 0.3f) / 0.3f
    if (s < 0f) return
    var y = p.y - if (s < 1f) 950f * (1 - s * s) else 0f
    var sx = 1f
    var sy = 1f
    if (s >= 1f) for (j in i..all.lastIndex) {
        val a = t - all[j].lands
        if (a < 0f) break
        if (candy) {
            val w = exp(-a * 7) * cos(a * 27) * (if (all[j].top) 0.24f else 0.1f) * (if (j == i) 1.5f else 1f)
            sy -= w
            sx += w * 0.35f
        } else {
            y -= abs(sin(a * 24)) * exp(-a * 9) * (if (all[j].top) 13f else 3.5f) * (i + 1f) / all.size
        }
    }
    if (t > out) y += 1500f * (t - out - (all.lastIndex - i) * 0.018f).coerceAtLeast(0f).pow(2)
    if (y * density > size.height) return
    val w = size.width * (if (p.top) 0.887f else 0.815f) * sx
    val h = p.h.dp.toPx() * sy.coerceAtLeast(0.2f)
    val x = (size.width - w) / 2
    val top = y.dp.toPx() + p.h.dp.toPx() - h
    val corner = CornerRadius(if (candy) h / 2 else 9.dp.toPx())
    val shape = Path().apply { addRoundRect(RoundRect(x, top, x + w, top + h, corner)) }
    if (room != null) {
        glass(room, Offset.Zero, Offset(x, top), Size(w, h), if (p.top) h / 2 else 12.dp.toPx().coerceAtMost(h / 2), fill, if (p.top) Pane.SOLID else Pane.ACCENT, press = (1f - sy).coerceIn(0f, 1f) * 2f)
    } else drawPath(shape, if (p.top) Brush.verticalGradient(listOf(lerp(fill, Color.White, 0.55f), fill, lerp(fill, Color.Black, if (candy) 0.06f else 0.32f)), top, top + h) else Brush.verticalGradient(listOf(fill, fill)))
    clipPath(shape) {
        if (room == null) drawRect(Color.White.copy(alpha = 0.16f), Offset(x, top), Size(w, 3.dp.toPx()))
        if (room == null) drawRect(Color.Black.copy(alpha = 0.2f), Offset(x, top + h - 5.dp.toPx()), Size(w, 5.dp.toPx()))
        if (p.top && t > hit) {
            // A glint running across the gold.
            val gx = x - 120.dp.toPx() + ((t - hit) * 420).dp.toPx() % 700.dp.toPx()
            drawRect(
                Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.7f), Color.Transparent), Offset(gx, top), Offset(gx + 100.dp.toPx(), top + 36.dp.toPx())),
                Offset(x, top), Size(w, h),
            )
        }
    }
    val fit = minOf(1f, w * 0.9f / p.label.size.width)
    val at = Offset(size.width / 2, top + h / 2)
    scale(fit, at) { drawText(p.label, color = text, topLeft = Offset(at.x - p.label.size.width / 2, at.y - p.label.size.height / 2)) }
}

/** What a finished workout adds up to. */
data class WorkoutTotal(val title: String, val lead: String, val amount: Int, val unit: String, val detail: String)

/** The total counts up while a soft light closes round the screen, and lands with one thud. */
@Composable
fun TotalLifted(total: WorkoutTotal, onDone: () -> Unit) {
    val c = Ex.colors
    val room = LocalGlass.current
    val family = Ex.family
    val candy = family.soft
    val view = LocalView.current
    val glow = remember(view) { Glow.create(view) }
    val done by rememberUpdatedState(onDone)
    val lights = c.pageGlow(family)
    val gold = c.gold(family)
    val sparks = remember { Sparks(family, if (family == ThemeFamily.ABYSS) listOf(Color.White, c.accent, lerp(c.accent, Color.White, 0.5f), gold) else if (candy) listOf(Color.White, gold, lerp(c.accent, Color.White, 0.45f), c.accent) else listOf(gold, Color(0xFFFFE7A0), c.accent, c.text), room != null) }
    val hit = 2.8f
    val end = hit + 3.4f
    // The moments the count moves on: slow, then quicker and quicker.
    val steps = remember(total) { (1 until STEPS).map { i -> 0.45f + (hit - 0.18f - 0.45f) * (1 - (1 - i / STEPS.toFloat()).pow(1.9f)) } }
    var t by remember { mutableFloatStateOf(0f) }
    val passed by remember(total) { derivedStateOf { if (t >= hit) STEPS else steps.count { it <= t } } }
    val shown = if (passed >= STEPS) total.amount else (total.amount * passed / STEPS.toFloat()).roundToInt()
    val format = remember { NumberFormat.getIntegerInstance(Locale.UK) }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = minOf(seg(t, 0f, 0.15f), 1 - seg(t, end - 0.35f, end)) }
            .screenBackground()
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = "${total.title}. ${total.lead} ${format.format(total.amount)} ${total.unit}. ${total.detail}"
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { done() },
    ) {
        val wide = maxWidth.value
        val middle = maxHeight.value * 0.44f
        LaunchedEffect(total) {
            Buzz.sequence(
                steps.mapIndexed { i, at -> Buzz.Hit(at, 7 + (i * 0.6f).roundToInt(), 0.35f + 0.5f * i / STEPS) } +
                    listOf(Buzz.Hit(hit, 140), Buzz.Hit(hit + 0.24f, 48, 0.65f), Buzz.Hit(hit + 0.8f, 36, 0.6f), Buzz.Hit(hit + 0.94f, 22, 0.45f)),
            )
            val start = withFrameNanos { it }
            var last = start
            var burst = false
            var owed = 0f
            while (t < end) withFrameNanos { now ->
                t = (now - start) / 1e9f
                val dt = ((now - last) / 1e9f).coerceIn(0f, 0.034f)
                last = now
                if (!burst && t >= hit) {
                    burst = true
                    sparks.burst(40, wide / 2, middle, 540f, 0f, 2 * PI.toFloat())
                }
                if (t > hit && t < hit + 1.1f) {
                    owed += dt * 34
                    while (owed >= 1f) {
                        sparks.drop(wide)
                        owed--
                    }
                }
                sparks.step(dt)
            }
            done()
        }
        DisposableEffect(Unit) { onDispose { Buzz.stopAll() } }

        Canvas(Modifier.fillMaxSize().graphicsLayer { translationY = jolt(t - hit, 9f) * density }) {
            val since = t - hit
            val beat = fade(since - 0.8f, 6f)
            glow.draw(
                this,
                GlowFrame(
                    front = if (since < 0f) seg(t, 0.4f, hit).pow(1.5f) * 1.02f else 1.1f,
                    power = (if (since < 0f) 0.8f * seg(t, 0.2f, 0.5f) else 0.8f + 0.65f * fade(since, 3f) + beat * 0.4f) * (1 - seg(since, 1.6f, 2.4f)),
                    head = if (since < 0f) seg(t, 0.3f, 0.5f) else fade(since, 6f),
                    thick = 19f + 18f * fade(abs(since), 2.8f) + beat * 8f,
                    flash = 0.5f * fade(since, 5f),
                ),
                t,
                lights,
            )
            with(sparks) { draw() }
        }
        Column(Modifier.fillMaxWidth().padding(top = maxHeight * 0.2f, start = 24.dp, end = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(total.title, style = Ex.type.display.copy(fontSize = 31.sp, lineHeight = 37.sp), color = c.text, textAlign = TextAlign.Center)
            Spacer(Modifier.height(40.dp))
            Text(total.lead, style = Ex.type.body, color = c.textMuted)
            val digits = format.format(shown)
            Text(
                digits,
                style = Ex.type.number.copy(fontSize = (if (format.format(total.amount).length > 5) 78 else 98).sp, lineHeight = 108.sp),
                color = c.text,
                modifier = Modifier.graphicsLayer {
                    val since = t - hit
                    val nudge = if (since < 0f) steps.lastOrNull { it <= t }?.let { 1 + 0.03f * fade(t - it, 16f) } ?: 1f else slam(since, 1.3f, candy) + 0.07f * fade(since - 0.8f, 9f)
                    scaleX = nudge
                    scaleY = nudge
                },
            )
            Text(total.unit, style = Ex.type.title, color = c.textMuted)
            Spacer(Modifier.height(30.dp))
            Text(total.detail, style = Ex.type.body, color = c.text, textAlign = TextAlign.Center, modifier = Modifier.graphicsLayer { alpha = seg(t, hit, hit + 0.5f) })
        }
    }
}

private const val STEPS = 26

/** A knock that dies away: how far the screen is off its place, in dp. */
private fun jolt(since: Float, size: Float): Float = if (since < 0f || since > 0.45f) 0f else size * (1 - since / 0.45f).pow(1.6f) * cos(since * 66)

/** Something arriving hard: big, then settling to 1. */
private fun slam(since: Float, from: Float, candy: Boolean): Float = when {
    since < 0f -> from
    since < 0.13f -> from + (0.94f - from) * (since / 0.13f).pow(2)
    candy -> 1f + (-0.06f * cos((since - 0.13f) * 22) + 0.1f * sin((since - 0.13f) * 22)) * exp(-(since - 0.13f) * 7)
    else -> 1f - 0.06f * exp(-(since - 0.13f) * 12) * cos((since - 0.13f) * 20)
}
