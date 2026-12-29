package com.stoicstrides.exercitium.ui.components

import com.stoicstrides.exercitium.ui.scene.water
import com.stoicstrides.exercitium.ui.scene.satinArc
import com.stoicstrides.exercitium.ui.scene.rememberSway
import com.stoicstrides.exercitium.ui.scene.pearl
import com.stoicstrides.exercitium.ui.scene.BowPainter
import com.stoicstrides.exercitium.ui.scene.Satin
import com.stoicstrides.exercitium.ui.glass.notes
import com.stoicstrides.exercitium.ui.glass.glassTube
import com.stoicstrides.exercitium.ui.glass.glass
import com.stoicstrides.exercitium.ui.glass.Place
import com.stoicstrides.exercitium.ui.glass.Pane
import com.stoicstrides.exercitium.ui.glass.LocalGlass
import com.stoicstrides.exercitium.ui.glass.Liquid
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.stoicstrides.exercitium.data.settings.ThemeFamily
import com.stoicstrides.exercitium.ui.theme.Buzz
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.ExColors
import com.stoicstrides.exercitium.ui.theme.ThemeColors
import com.stoicstrides.exercitium.ui.theme.gold
import com.stoicstrides.exercitium.ui.theme.onGold
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first

/**
 * The rest on the ring: grab the rim to change it. A full turn is [turnSec], your usual rest. Longer than
 * that goes round again in gold, over the part already there.
 */
class RingRest(val leftSec: () -> Float, val turnSec: Int, val onSet: (Int) -> Unit) {
    /** As far as it can be turned: ten minutes, or three times round if that's more. */
    val mostSec: Int get() = maxOf(600, minOf(turnSec * 3, 3600))
}

/** Where a ring filled [fraction] times has got to: whole turns underneath, and how much of the next is on top. */
data class Laps(val under: Int, val part: Float) {
    companion object {
        fun of(fraction: Float): Laps {
            if (fraction <= 0f) return Laps(0, 0f)
            // Exactly full is one whole turn, not the start of a second.
            val under = (ceil(fraction) - 1).toInt()
            return Laps(under, fraction - under)
        }
    }
}

/**
 * The big timer: tap the middle to start, stop or go early. The filled part springs between states, so
 * it winds up for the count-in, snaps shut when a set stops and swings round to the rest.
 */
@Composable
fun TimerRing(
    time: String,
    label: String,
    fraction: () -> Float,
    onTap: (() -> Unit)?,
    modifier: Modifier = Modifier,
    topLabel: String? = null,
    hint: String? = null,
    pulse: Boolean = false,
    /** Makes the ring kick when it changes, such as each second of the count-in. */
    beat: Any? = null,
    beatSize: Float = 0.03f,
    /** Sends a wave out from the ring when it changes. */
    wave: Any? = null,
    rest: RingRest? = null,
) {
    val c = Ex.colors
    val family = Ex.family
    val feel = Ex.feel
    val reduced = Ex.reducedMotion
    val interaction = remember { MutableInteractionSource() }
    val press by rememberPressScale(interaction, 0.95f)
    val breathing = rememberInfiniteTransition(label = "breathe")
    val breathe by breathing.animateFloat(
        initialValue = 1f,
        targetValue = if (pulse && !reduced) 1.025f else 1f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "breatheScale",
    )

    // The rim while a finger is on it.
    var turning by remember { mutableStateOf(false) }
    var turned by remember { mutableFloatStateOf(0f) }
    val restNow by rememberUpdatedState(rest)
    val goal = { restNow?.let { r -> if (turning) turned / r.turnSec else r.leftSec() / r.turnSec } ?: fraction() }
    val shown = follow(feel.ringStiffness, feel.ringDrag, hold = { turning }, target = goal)
    // Springing up to a full ring overshoots it a little, which mustn't look like a second lap.
    val lapping = remember { booleanArrayOf(false) }
    val room = LocalGlass.current
    val place = remember { Place() }
    val sea = family == ThemeFamily.ABYSS
    val silk = family == ThemeFamily.RIBBON
    val sway = rememberSway(sea || silk)
    val satin = remember(c) { Satin(c) }
    val bows = remember { BowPainter() }
    val handle by animateFloatAsState(if (rest != null) 1f else 0f, if (reduced) snap() else feel.settle(), label = "handle")

    val kick = remember { Animatable(1f) }
    var lastBeat by remember { mutableStateOf(beat) }
    LaunchedEffect(beat) {
        if (beat != lastBeat && beat != null && !reduced) {
            kick.animateTo(1f, if (feel.bouncy) keyframes {
                durationMillis = 420
                1f + beatSize * 1.4f at 90
                1f - beatSize * 0.7f at 200
                1f + beatSize * 0.3f at 310
            } else keyframes {
                durationMillis = 300
                1f - beatSize at 90
            })
        }
        lastBeat = beat
    }
    val ripple = remember { Animatable(1f) }
    var lastWave by remember { mutableStateOf(wave) }
    LaunchedEffect(wave) {
        if (wave != lastWave && wave != null && !reduced) {
            ripple.snapTo(0f)
            ripple.animateTo(1f, tween(620, easing = LinearOutSlowInEasing))
        }
        lastWave = wave
    }

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val d = min(maxWidth, maxHeight) * 0.94f
        Box(
            Modifier
                .size(d)
                .graphicsLayer {
                    val s = press * breathe * kick.value
                    scaleX = s
                    scaleY = s
                }
                .pointerInput(rest != null) {
                    if (rest == null) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val mid = Offset(size.width / 2f, size.height / 2f)
                        fun angle(o: Offset) = atan2(o.y - mid.y, o.x - mid.x) * 180f / PI.toFloat()
                        val from = down.position - mid
                        if (hypot(from.x, from.y) < size.width / 2f * 0.74f) return@awaitEachGesture
                        val r = restNow ?: return@awaitEachGesture
                        down.consume()
                        val most = maxOf(r.mostSec.toFloat(), r.leftSec())
                        turned = r.leftSec().coerceIn(5f, most)
                        var stop = (turned / 5).roundToInt() * 5
                        var a = angle(down.position)
                        turning = true
                        Buzz.press()
                        val finished = drag(down.id) {
                            it.consume()
                            val now = angle(it.position)
                            var delta = now - a
                            if (delta > 180) delta -= 360
                            if (delta < -180) delta += 360
                            a = now
                            turned = (turned + delta / 360f * r.turnSec).coerceIn(5f, most)
                            val s = (turned / 5).roundToInt() * 5
                            if (s != stop) {
                                stop = s
                                if (s % r.turnSec == 0) Buzz.firm() else Buzz.tick()
                            }
                        }
                        if (finished) restNow?.onSet?.invoke(stop)
                        turning = false
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize().notes(place)) {
                val stroke = if (room != null) (size.minDimension * 0.1f).coerceIn(16.dp.toPx(), 32.dp.toPx()) else (size.minDimension * 0.058f).coerceIn(9.dp.toPx(), 17.dp.toPx())
                // Ribbon leaves room above for its bow.
                val inset = stroke / 2 + if (silk) (size.minDimension * 0.045f).coerceAtLeast(2.dp.toPx()) else 2.dp.toPx()
                val radius = size.minDimension / 2 - inset
                val arc = Size(radius * 2, radius * 2)
                if (ripple.value < 1f) {
                    drawCircle(c.accent.copy(alpha = 0.8f * (1f - ripple.value)), radius * (0.96f + 0.6f * ripple.value), style = Stroke(5.dp.toPx() * (1f - ripple.value) + 1f))
                }
                val thin = 3.5.dp.toPx()
                if (room == null) {
                    drawCircle(c.surface, radius = if (sea) radius else radius - stroke / 2 - 1.dp.toPx())
                    drawCircle(if (sea) c.outline else c.accentSoft, radius = radius, style = Stroke(if (sea) 1.5.dp.toPx() else if (silk) stroke * 0.45f else stroke))
                }
                val at = shown.floatValue.coerceAtLeast(0f)
                val over = goal() > 1.0005f
                if (over) lapping[0] = true else if (at <= 1f) lapping[0] = false
                val f = if (lapping[0]) at else at.coerceAtMost(1f)
                val laps = Laps.of(f)
                // Each lap covers the one before: accent, gold, accent...
                val colours = listOf(c.accent, c.lap(family))
                if (room != null) {
                    val face = radius - stroke / 2
                    glass(room, place.at, Offset(center.x - face, center.y - face), Size(face * 2, face * 2), face, c.surface, Pane.WELL, press = (1f - press) / 0.06f, shade = 0f)
                    glassTube(
                        room, place.at, radius, stroke / 2,
                        Liquid(
                            fill = laps.part, colour = colours[laps.under % 2], under = if (laps.under > 0) colours[(laps.under - 1) % 2] else null,
                            time = if (reduced) 0f else SystemClock.uptimeMillis() % 1_000_000L / 1000f,
                            // It lags behind where it's going, and swings past, so it rocks as it settles.
                            slosh = if (reduced || turning) 0f else (goal() - at) * 16f + (1f - press) * 8f,
                            glow = if (onTap != null && f > 0.002f) 1f else 0.4f,
                        ),
                    )
                } else if (sea) {
                    // The window fills with water, and it drains as you come up for the next set.
                    val rock = if (reduced || turning) 0f else (goal() - at) * 6f
                    water(center, radius - thin, if (laps.under > 0) 1f else laps.part, rock, sway.floatValue, c.accent, c, busy = if (pulse) 1f else 0f)
                    if (laps.under > 0) drawCircle(colours[(laps.under - 1) % 2], radius, style = Stroke(thin))
                } else if (silk) {
                    if (laps.under > 0) satinArc(center, radius, stroke, 1f, satin, if (laps.under % 2 == 0) colours[1] else null)
                } else if (laps.under > 0) drawCircle(colours[(laps.under - 1) % 2], radius, style = Stroke(stroke))
                if (room == null && sea && laps.part > 0.002f) {
                    val turn = 360f * laps.part
                    drawArc(colours[laps.under % 2].copy(alpha = 0.22f), -90f, turn, false, Offset(inset, inset), arc, style = Stroke(thin * 3.4f, cap = StrokeCap.Round))
                    drawArc(colours[laps.under % 2], -90f, turn, false, Offset(inset, inset), arc, style = Stroke(thin, cap = StrokeCap.Round))
                } else if (room == null && silk) satinArc(center, radius, stroke, laps.part, satin, if (laps.under % 2 == 1) colours[1] else null)
                else if (room == null && laps.part > 0.002f) drawArc(colours[laps.under % 2], -90f, 360f * laps.part, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
                restNow?.let { r ->
                    // A mark every 15 seconds (30 for a long rest), and a gold one at the top for your usual rest.
                    val outer = radius - stroke / 2 - 4.dp.toPx()
                    val each = if (r.turnSec <= 180) 15 else if (r.turnSec <= 600) 30 else 300
                    for (s in each until r.turnSec step each) rotate(s * 360f / r.turnSec) {
                        drawLine(c.textMuted, Offset(center.x, center.y - outer), Offset(center.x, center.y - outer + 6.dp.toPx()), 2.5.dp.toPx(), StrokeCap.Round)
                    }
                    if (!silk) drawLine(c.gold(family), Offset(center.x, center.y - outer), Offset(center.x, center.y - outer + 11.dp.toPx()), 4.dp.toPx(), StrokeCap.Round)
                }
                // Tied when you're ready to lift. It comes undone for the rest, and ties itself again as the rest runs down.
                if (silk) with(bows) { paint(Offset(center.x, center.y - radius), radius * 0.32f, if (restNow != null) (1f - f).coerceIn(0.04f, 1f) else 1f, sway.floatValue, satin, tails = 0.62f) }
                if (handle > 0.01f) rotate(f * 360f) {
                    val h = Offset(center.x, center.y - radius)
                    val s = handle * (if (turning) 1.18f else 1f)
                    val hr = (stroke * if (room != null) 0.62f else 1.05f).coerceAtLeast(14.dp.toPx()) * s
                    if (silk) rotate(-f * 360f, h) { pearl(h, hr) } else if (sea && room == null) {
                        drawCircle(c.surface, hr, h)
                        drawCircle(c.gold(family).copy(alpha = 0.30f), hr * 1.25f, h)
                        drawCircle(c.gold(family), hr * 0.92f, h)
                    } else if (room == null) {
                        // Edged, so it still stands out from a gold lap.
                        drawCircle(c.surface, hr + 2.5.dp.toPx() * handle, h)
                        drawCircle(c.gold(family), hr, h)
                    } else rotate(-f * 360f, h) {
                        // Turned back, so the light on it stays where the light is.
                        glass(room, place.at, h - Offset(hr, hr), Size(hr * 2, hr * 2), hr, c.gold(family), Pane.SOLID)
                    }
                    listOf(-1f, 1f).forEach { k ->
                        val x = h.x + k * hr * 0.22f
                        drawLine(if (silk) c.accent.takeIf { !c.isDark } ?: c.onAccent else c.onGold(family), Offset(x, h.y - hr * 0.36f), Offset(x, h.y + hr * 0.36f), 2.dp.toPx() * s, StrokeCap.Round)
                    }
                }
            }
            Box(
                modifier = Modifier
                    .size(if (rest != null) d * 0.74f else d)
                    .clip(CircleShape)
                    .then(
                        if (onTap != null) {
                            Modifier.clickable(interactionSource = interaction, indication = ripple(), role = Role.Button, onClickLabel = label.lowercase(), onClick = onTap)
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    val seconds = if (turning) (turned / 5).roundToInt() * 5 else null
                    if (topLabel != null) Text(topLabel, style = Ex.type.label.copy(fontSize = (d.value * 0.068f).coerceIn(12f, 18f).sp), color = c.textMuted)
                    Text(
                        seconds?.let(com.stoicstrides.exercitium.domain.units.Units::formatDuration) ?: time,
                        style = Ex.type.number.copy(fontSize = (d.value * 0.21f).sp, lineHeight = (d.value * 0.23f).sp),
                        color = c.text,
                    )
                    Text(label, style = Ex.type.label.copy(fontSize = (d.value * 0.076f).coerceIn(12f, 20f).sp, letterSpacing = 0.16.em), color = c.accent)
                    if (hint != null) Text(if (turning) " " else hint, style = Ex.type.bodySmall.copy(fontSize = (d.value * 0.058f).coerceIn(11f, 15f).sp), color = c.textMuted, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** The colour of a second lap: gold, unless the accent has been set to something too close to it. */
private fun ExColors.lap(family: ThemeFamily): Color = gold(family).takeIf { ThemeColors.different(it, accent) } ?: text

/**
 * Chases [target] on a spring, keeping its speed when the target moves, so a timer that changes every
 * frame can still be sprung. Sleeps once it has caught up. While [hold] is true it stays exactly on target.
 */
@Composable
fun follow(stiffness: Float, drag: Float, hold: () -> Boolean = { false }, target: () -> Float): FloatState {
    val place = remember { mutableFloatStateOf(0f) }
    val aim by rememberUpdatedState(target)
    val held by rememberUpdatedState(hold)
    val reduced = Ex.reducedMotion
    LaunchedEffect(reduced, stiffness) {
        var speed = 0f
        var last = 0L
        while (true) {
            if (abs(aim() - place.floatValue) < 0.0004f && abs(speed) < 0.001f) {
                speed = 0f
                last = 0L
                snapshotFlow { aim() }.first { abs(it - place.floatValue) >= 0.0004f }
            }
            withFrameNanos { now ->
                val to = aim()
                if (reduced || held()) {
                    place.floatValue = to
                    speed = 0f
                } else {
                    val dt = if (last == 0L) 0.008f else ((now - last) / 1e9f).coerceIn(0f, 0.034f)
                    var at = place.floatValue
                    repeat(4) {
                        speed += ((to - at) * stiffness - speed * drag) * dt / 4
                        at += speed * dt / 4
                    }
                    place.floatValue = at
                }
                last = now
            }
        }
    }
    return place
}
