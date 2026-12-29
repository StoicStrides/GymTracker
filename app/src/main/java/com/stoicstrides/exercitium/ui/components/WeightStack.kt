package com.stoicstrides.exercitium.ui.components

import com.stoicstrides.exercitium.ui.glass.forWhite
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import com.stoicstrides.exercitium.ui.theme.ExColors
import com.stoicstrides.exercitium.ui.glass.GlassRoom
import com.stoicstrides.exercitium.ui.scene.rememberSway
import com.stoicstrides.exercitium.ui.scene.pearl
import com.stoicstrides.exercitium.ui.scene.jelly
import com.stoicstrides.exercitium.ui.scene.hanging
import com.stoicstrides.exercitium.ui.scene.bubble
import com.stoicstrides.exercitium.ui.scene.Satin
import com.stoicstrides.exercitium.ui.glass.notes
import com.stoicstrides.exercitium.ui.glass.glass
import com.stoicstrides.exercitium.ui.glass.Place
import com.stoicstrides.exercitium.ui.glass.Pane
import com.stoicstrides.exercitium.ui.glass.LocalGlass
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stoicstrides.exercitium.data.settings.ThemeFamily
import com.stoicstrides.exercitium.domain.Rungs
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.gold
import com.stoicstrides.exercitium.ui.theme.onGold
import kotlin.math.roundToInt

/**
 * A machine's weight stack. Slide the pin and it clicks into each plate; everything above the pin is
 * what you're lifting. A weight that isn't one of the machine's slides in as a gold plate.
 *
 * [lift] is how far the chosen plates are raised, in dp. It is read while drawing, so the plates can
 * move every frame without the screen being rebuilt.
 */
@Composable
fun WeightStack(
    rungs: Rungs,
    selected: Int,
    label: (Double) -> String,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    lift: () -> Float = { 0f },
) {
    val c = Ex.colors
    val family = Ex.family
    val candy = family == ThemeFamily.CANDY_PINK
    val feel = Ex.feel
    val reduced = Ex.reducedMotion
    val measurer = rememberTextMeasurer()
    val style = Ex.type.label.copy(fontSize = if (rungs.all.size > 13) 12.sp else 14.sp, lineHeight = 16.sp, letterSpacing = 0.sp)
    val labels: List<TextLayoutResult> = remember(rungs, style) { rungs.all.map { measurer.measure(label(it), style, maxLines = 1) } }

    var dragging by remember { mutableStateOf(false) }
    var finger by remember { mutableFloatStateOf(0f) }
    val pin by animateFloatAsState(
        targetValue = if (dragging) finger else selected.toFloat(),
        animationSpec = if (reduced || dragging) snap() else feel.snap(),
        label = "pin",
    )
    val grip by animateFloatAsState(if (dragging) 1f else 0f, if (reduced) snap() else feel.snap(), label = "grip")

    // A newly typed weight slides in from the side.
    val arrive = remember { Animatable(1f) }
    var known by remember { mutableStateOf(rungs.own) }
    var newest by remember { mutableStateOf<Double?>(null) }
    LaunchedEffect(rungs.own) {
        val fresh = (rungs.own - known).firstOrNull()
        known = rungs.own
        if (fresh != null && !reduced) {
            newest = fresh
            arrive.snapTo(0f)
            arrive.animateTo(1f, feel.settle())
        }
    }

    val room = LocalGlass.current
    val place = remember { Place() }
    val count = rungs.all.size
    val picked by rememberUpdatedState(selected)
    val pick by rememberUpdatedState(onPick)
    val scene = family == ThemeFamily.ABYSS || family == ThemeFamily.RIBBON
    val sway = rememberSway(scene)
    val satin = remember(c) { Satin(c) }
    Canvas(
        modifier
            .notes(place)
            .semantics {
                contentDescription = "Weight stack"
                stateDescription = rungs.all.getOrNull(selected)?.let(label) ?: ""
                progressBarRangeInfo = ProgressBarRangeInfo(selected.toFloat(), 0f..(count - 1).coerceAtLeast(1).toFloat(), (count - 2).coerceAtLeast(0))
                setProgress { v ->
                    pick(v.roundToInt().coerceIn(0, count - 1))
                    true
                }
            }
            .then(
                if (!enabled) Modifier else Modifier.pointerInput(count) {
                    fun at(y: Float) {
                        val g = StackGeometry(size.width.toFloat(), size.height.toFloat(), count, density)
                        val p = ((y - g.top) / g.pitch - 0.5f).coerceIn(-0.4f, count - 0.6f)
                        val i = p.roundToInt().coerceIn(0, count - 1)
                        // The pin follows the finger, but holds on to each plate a little.
                        finger = i + (p - i) * 0.5f
                        if (i != picked) pick(i)
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        at(down.position.y)
                        dragging = true
                        drag(down.id) {
                            it.consume()
                            at(it.position.y)
                        }
                        dragging = false
                    }
                },
            ),
    ) {
        if (count == 0) return@Canvas
        val g = StackGeometry(size.width, size.height, count, density)
        val raise = lift().dp.toPx()
        val gold = c.gold(family)
        val onGold = c.onGold(family)
        if (scene) {
            val pull = if (dragging || reduced) 0f else (selected - pin).coerceIn(-1.5f, 1.5f)
            drawScene(
                family, c, room, place.at, g, pin, grip, pull, lift(), sway.floatValue, satin,
                Marks(rungs, labels, selected, newest, arrive.value), gold,
            )
            return@Canvas
        }
        val rail = CornerRadius(3.dp.toPx())
        fun rod(x: Float) {
            val s = Size(5.dp.toPx(), size.height)
            if (room == null) drawRoundRect(c.outline, Offset(x, 0f), s, rail) else glass(room, place.at, Offset(x, 0f), s, 2.5.dp.toPx(), c.outline, Pane.RAISED, shade = 0.4f)
        }
        rod(g.left - 8.dp.toPx())
        rod(g.right + 3.dp.toPx())
        // The cable, above the plates.
        drawRoundRect(c.textMuted, Offset((g.left + g.right) / 2 - 3.dp.toPx(), -6.dp.toPx() - raise), Size(6.dp.toPx(), g.top + 8.dp.toPx()), rail)

        val corner = if (candy) CornerRadius(g.plate / 2) else CornerRadius(4.dp.toPx())
        rungs.all.forEachIndexed { i, kg ->
            val chosen = i == selected
            val on = i <= selected
            val own = rungs.isOwn(i)
            val fill = when {
                chosen -> if (own) gold else c.accent
                on -> c.accentSoft
                else -> c.surfaceRaised
            }
            // How near the pin is, so the colour runs from plate to plate as it passes.
            val near = (1f - kotlin.math.abs(pin - i)).coerceIn(0f, 1f)
            val text = when {
                chosen -> if (own) onGold else c.onAccent
                on -> c.text
                else -> c.textMuted
            }
            val slide = if (kg == newest) (1f - arrive.value) * 90.dp.toPx() else 0f
            val fade = if (kg == newest) arrive.value.coerceIn(0f, 1f) else 1f
            val grow = if (chosen) 1f + 0.09f * grip else 1f
            val w = (g.right - g.left) * grow
            val h = g.plate * (if (chosen) 1f + 0.12f * grip else 1f)
            val x = (g.left + g.right) / 2 - w / 2 + slide
            val y = g.top + i * g.pitch - (h - g.plate) / 2 - if (on) raise else 0f
            if (room != null) {
                val lit = chosen || near > 0.5f
                glass(
                    room, place.at, Offset(x, y), Size(w, h), if (candy) h / 2 else 6.dp.toPx(),
                    if (own) gold.copy(alpha = if (chosen) 1f else 0.9f) else if (on || lit) c.accent else c.surfaceRaised,
                    if (chosen) (if (own) Pane.TINT else Pane.ACCENT) else Pane.RAISED,
                    press = if (chosen) grip else near * 0.6f, alpha = fade, shade = 0.45f,
                )
            } else drawRoundRect(fill.copy(alpha = fill.alpha * fade), Offset(x, y), Size(w, h), corner)
            if (room == null) drawRoundRect((if (own) gold else if (chosen) c.accent else c.outline).copy(alpha = fade), Offset(x, y), Size(w, h), corner, style = Stroke(1.dp.toPx()))
            val t = labels[i]
            drawText(t, color = text.copy(alpha = text.alpha * fade), topLeft = Offset(x + w / 2 - t.size.width / 2, y + h / 2 - t.size.height / 2))
        }
        val pinY = g.top + pin * g.pitch + g.plate / 2 - raise
        if (room == null) drawPin(g, pinY, 1f + 0.18f * grip, gold, onGold, lerp(gold, Color.Black, 0.35f)) else {
            // A bead of gold. Moving fast, it's drawn out along the way it's going.
            val r = 15.dp.toPx() * (1f + 0.18f * grip)
            val pull = if (dragging || reduced) 0f else (selected - pin).coerceIn(-1.5f, 1.5f) * 0.16f
            val cx = g.right + 28.dp.toPx()
            glass(room, place.at, Offset(g.right - 16.dp.toPx(), pinY - 3.dp.toPx()), Size(cx - g.right + 12.dp.toPx(), 6.dp.toPx()), 3.dp.toPx(), gold, Pane.SOLID, shade = 0.4f)
            val rx = r * (1f - kotlin.math.abs(pull) * 0.6f)
            val ry = r * (1f + kotlin.math.abs(pull))
            glass(room, place.at, Offset(cx - rx, pinY - ry), Size(rx * 2, ry * 2), minOf(rx, ry), gold, Pane.SOLID, shade = 0.7f)
            grips(cx, pinY, r, 1f + 0.18f * grip, onGold)
        }
    }
}

private class Marks(val rungs: Rungs, val labels: List<TextLayoutResult>, val selected: Int, val newest: Double?, val arrive: Float)

/**
 * Abyss: the weights are depths, and the jellyfish drifts at the one you've picked.
 * Ribbon: they're marked down the side, and the pearl on the ribbon hangs beside the one you've picked.
 */
private fun DrawScope.drawScene(
    family: ThemeFamily, c: ExColors, room: GlassRoom?, at: Offset, g: StackGeometry, pin: Float, grip: Float, pull: Float,
    raise: Float, t: Float, satin: Satin, marks: Marks, gold: Color,
) {
    val sea = family == ThemeFamily.ABYSS
    val edge = 4.dp.toPx()
    val round = 20.dp.toPx()
    val box = Size(size.width - edge, size.height)
    if (room != null) glass(room, at, Offset(edge, 0f), box, round, c.surface, Pane.WELL, shade = 0.3f)
    else if (sea) {
        val light = if (c.isDark) Color(0xFF26687A) else Color.White
        drawRoundRect(Brush.verticalGradient(0f to light.copy(alpha = if (c.isDark) 0.55f else 0.9f), 1f to (if (c.isDark) Color.Black.copy(alpha = 0.5f) else c.accent.copy(alpha = 0.22f))), Offset(edge, 0f), box, CornerRadius(round))
        drawRoundRect(c.outline, Offset(edge, 0f), box, CornerRadius(round), style = Stroke(0.75.dp.toPx()))
    }
    val ends = g.left + 40.dp.toPx()
    val mid = (ends + 20.dp.toPx() + size.width - 8.dp.toPx()) / 2
    val y = g.top + pin * g.pitch + g.plate / 2
    marks.rungs.all.forEachIndexed { i, kg ->
        val near = (1f - kotlin.math.abs(pin - i) / 1.6f).coerceIn(0f, 1f)
        val own = marks.rungs.isOwn(i)
        val new = kg == marks.newest
        val fade = if (new) marks.arrive.coerceIn(0f, 1f) else 1f
        val slide = if (new) (1f - marks.arrive) * 60.dp.toPx() else 0f
        val my = g.top + i * g.pitch + g.plate / 2
        val label = marks.labels[i]
        val chosen = i == marks.selected
        if (chosen) {
            val w = label.size.width + 16.dp.toPx()
            val h = (g.plate + 3.dp.toPx()).coerceIn(label.size.height.toFloat(), 26.dp.toPx())
            drawRoundRect(if (room != null) c.accent.forWhite() else c.accent, Offset(ends - w + 8.dp.toPx() + slide, my - h / 2), Size(w, h), CornerRadius(h / 2), alpha = fade)
        }
        drawText(label, color = (if (chosen) c.onAccent else lerp(c.textMuted, c.text, near)).copy(alpha = fade), topLeft = Offset(ends - label.size.width + slide, my - label.size.height / 2))
        // A weight you added has its mark in gold.
        drawLine(
            (if (own) gold else lerp(c.textMuted, c.accent, near)).copy(alpha = (if (own) 1f else 0.35f + 0.65f * near) * fade),
            Offset(ends + 12.dp.toPx(), my), Offset(ends + (16f + 7f * near).dp.toPx(), my), (if (own) 2.2f else 1.3f).dp.toPx(), StrokeCap.Round,
        )
    }
    val up = raise.dp.toPx()
    val lit = (raise / 14f).coerceIn(0f, 1f)
    if (sea) {
        val clip = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(edge, 0f, size.width, size.height, CornerRadius(round))) }
        clipPath(clip) {
            for (i in 0 until 4) {
                val go = (t * (0.10f + 0.02f * i) + i * 0.27f) % 1f
                bubble(Offset(mid + (i - 1.5f) * 13.dp.toPx() + kotlin.math.sin(t + i) * 3.dp.toPx(), y - 14.dp.toPx() - go * 64.dp.toPx()), (1.5f + i % 3).dp.toPx(), c.accent, 0.5f * (1f - go) * (if (t == 0f) 0f else 1f))
            }
            // Drawn out a little as it swims from one depth to another.
            jelly(Offset(mid, y - up * 1.4f + kotlin.math.sin(t * 0.9f) * 2.dp.toPx() - pull * 3.dp.toPx()), 38.dp.toPx() * (1f + 0.16f * grip), t, (0.32f + 0.3f * grip + 0.6f * lit).coerceAtMost(1f), c)
        }
    } else {
        val depth = pin / (marks.rungs.all.size - 1).coerceAtLeast(1)
        val r = (9f + 5f * depth).dp.toPx() * (1f + 0.14f * grip)
        // A light pearl swings freely. A heavy one pulls the ribbon straight.
        val swing = if (t == 0f) 0f else ((1f - depth * 0.7f) * 3.2f + lit * 4f).dp.toPx() + kotlin.math.abs(pull) * 3.dp.toPx()
        val end = hanging(mid, -2.dp.toPx(), y - r * 0.8f - up * 1.2f, 13.dp.toPx(), swing, t, 1.1f, satin)
        pearl(Offset(end.x, end.y + r * 0.8f), r)
    }
}

private class StackGeometry(width: Float, height: Float, count: Int, density: Float) {
    val left = 14f * density
    val right = width - 48f * density
    val top = 30f * density
    val pitch = (height - top) / count.coerceAtLeast(1)
    val plate = pitch - 2.5f * density
}

private fun DrawScope.drawPin(g: StackGeometry, y: Float, scale: Float, gold: Color, onGold: Color, edge: Color) {
    val r = 16.dp.toPx() * scale
    val cx = g.right + 28.dp.toPx()
    drawLine(edge, Offset(g.right - 14.dp.toPx(), y + 1.dp.toPx()), Offset(cx, y + 1.dp.toPx()), 7.dp.toPx(), StrokeCap.Round)
    drawLine(gold, Offset(g.right - 14.dp.toPx(), y), Offset(cx, y), 5.dp.toPx(), StrokeCap.Round)
    drawCircle(edge, r, Offset(cx, y + 2.dp.toPx()))
    drawCircle(gold, r, Offset(cx, y))
    grips(cx, y, r, scale, onGold)
}

private fun DrawScope.grips(cx: Float, y: Float, r: Float, scale: Float, onGold: Color) {
    listOf(-3f, 3f).forEach { d ->
        val dy = d.dp.toPx() * scale
        drawLine(onGold.copy(alpha = 0.7f), Offset(cx - r * 0.42f, y + dy), Offset(cx + r * 0.42f, y + dy), 2.dp.toPx(), StrokeCap.Round)
    }
}
