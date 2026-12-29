package com.stoicstrides.exercitium.ui.components

import androidx.compose.ui.geometry.Size
import com.stoicstrides.exercitium.ui.glass.notes
import com.stoicstrides.exercitium.ui.glass.glass
import com.stoicstrides.exercitium.ui.glass.Place
import com.stoicstrides.exercitium.ui.glass.Pane
import com.stoicstrides.exercitium.ui.glass.LocalGlass
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stoicstrides.exercitium.ui.theme.Buzz
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.gold
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * A dial to drag or flick. It ticks past every stop, with a firmer click at [firmAt] (such as last
 * time's weight), and settles on one.
 *
 * [labelled] says which stops carry a number, so fine dials can label only the whole ones.
 * [grabAtOnce] takes the finger straight away; leave it off inside anything that scrolls.
 */
@Composable
fun Dial(
    count: Int,
    index: Int,
    label: (Int) -> String,
    onIndex: (Int) -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 84.dp,
    spacing: Dp = 46.dp,
    labelled: (Int) -> Boolean = { true },
    special: (Int) -> Boolean = { false },
    firmAt: Int? = null,
    grabAtOnce: Boolean = true,
    /** Greyed until it's touched, when it's only suggesting a value. */
    active: Boolean = true,
    /** Read out for each stop, when the number on it isn't the whole story. */
    describe: (Int) -> String = label,
) {
    if (count <= 0) return
    val room = LocalGlass.current
    val place = remember { Place() }
    val c = Ex.colors
    val family = Ex.family
    val feel = Ex.feel
    val reduced = Ex.reducedMotion
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer()
    val style = Ex.type.label.copy(fontSize = 19.sp, lineHeight = 22.sp, letterSpacing = 0.sp)
    val at = remember { Animatable(index.toFloat()) }
    var touching by remember { mutableStateOf(false) }
    var stop by remember { mutableStateOf(index) }
    val pick by rememberUpdatedState(onIndex)
    val firm by rememberUpdatedState(firmAt)

    fun passed(position: Float) {
        val i = position.roundToInt().coerceIn(0, count - 1)
        if (i == stop) return
        stop = i
        if (i == firm) Buzz.firm() else Buzz.tick()
        pick(i)
    }
    // Moved from outside: + and −, or typed.
    LaunchedEffect(index, touching) {
        if (!touching && index != stop) {
            stop = index
            if (reduced || abs(at.value - index) > 40) at.snapTo(index.toFloat()) else at.animateTo(index.toFloat(), feel.snap())
        }
    }

    Canvas(
        modifier
            .notes(place)
            .fillMaxWidth()
            .height(height)
            .clipToBounds()
            .semantics {
                contentDescription = description
                stateDescription = describe(index)
                progressBarRangeInfo = ProgressBarRangeInfo(index.toFloat(), 0f..(count - 1).coerceAtLeast(1).toFloat())
                setProgress { v ->
                    pick(v.roundToInt().coerceIn(0, count - 1))
                    true
                }
            }
            .pointerInput(count, grabAtOnce) {
                val step = spacing.toPx()
                var glide: Job? = null
                awaitEachGesture {
                    val down = awaitFirstDown()
                    glide?.cancel()
                    val start = if (grabAtOnce) down.also { it.consume() } else {
                        awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
                    }
                    touching = true
                    val from = at.value
                    val x0 = start.position.x
                    val speed = VelocityTracker().apply { addPointerInputChange(start) }
                    var last = from
                    drag(start.id) {
                        it.consume()
                        speed.addPointerInputChange(it)
                        var p = from - (it.position.x - x0) / step
                        // The ends pull back like elastic.
                        if (p < 0) p *= 0.35f
                        if (p > count - 1) p = count - 1 + (p - (count - 1)) * 0.35f
                        last = p
                        scope.launch { at.snapTo(p) }
                        passed(p)
                    }
                    val v = -speed.calculateVelocity().x / step
                    glide = scope.launch {
                        at.snapTo(last)
                        if (!reduced && abs(v) > 2f) {
                            at.updateBounds(0f, count - 1f)
                            at.animateDecay(v, exponentialDecay(frictionMultiplier = 1.5f)) { passed(value) }
                            at.updateBounds(null, null)
                        }
                        touching = false
                        at.animateTo(stop.toFloat(), feel.snap())
                    }
                }
            },
    ) {
        val step = spacing.toPx()
        val mid = size.width / 2
        val p = at.value
        val reach = mid / step + 1
        val gold = c.gold(family)
        val lo = floor(p - reach).toInt().coerceAtLeast(0)
        val hi = ceil(p + reach).toInt().coerceAtMost(count - 1)
        for (i in lo..hi) {
            val x = mid + (i - p) * step
            val near = (1f - abs(i - p)).coerceIn(0f, 1f)
            val major = labelled(i)
            val base = if (major) 18.dp.toPx() else 10.dp.toPx()
            val tint = when {
                special(i) -> gold
                active -> lerp(c.outline, c.accent, near)
                else -> c.outline
            }
            drawLine(tint, Offset(x, 0f), Offset(x, base + near * 12.dp.toPx()), if (major) 3.dp.toPx() else 1.5.dp.toPx(), StrokeCap.Round)
            if (major) {
                val t = measurer.measure(label(i), style, maxLines = 1)
                val cy = 38.dp.toPx() + (size.height - 38.dp.toPx()) / 2 - 2.dp.toPx()
                scale(0.86f + 0.44f * near * (if (step > 30.dp.toPx()) 1f else 0.4f), Offset(x, cy)) {
                    drawText(t, color = if (active) lerp(c.textMuted, c.accent, near) else c.textMuted, topLeft = Offset(x - t.size.width / 2, cy - t.size.height / 2))
                }
            }
        }
        if (room != null) {
            // A bead that leans the way the dial is being spun.
            val pull = (at.value - stop).coerceIn(-0.5f, 0.5f)
            val r = 7.dp.toPx()
            val rx = r * (1f + kotlin.math.abs(pull) * 0.5f)
            glass(room, place.at, Offset(mid - rx - pull * 4.dp.toPx(), 2.dp.toPx()), Size(rx * 2, r * 2), r, gold, Pane.SOLID, shade = 0.5f)
            return@Canvas
        }
        val m = Path().apply {
            moveTo(mid - 9.dp.toPx(), 0f)
            lineTo(mid + 9.dp.toPx(), 0f)
            lineTo(mid, 11.dp.toPx())
            close()
        }
        drawPath(m, gold)
    }
}
