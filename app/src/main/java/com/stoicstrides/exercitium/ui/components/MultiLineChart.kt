package com.stoicstrides.exercitium.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stoicstrides.exercitium.domain.ChartPoint
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.Haptics
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** One line on a [MultiLineChart]. Series on the right axis share that axis's scale. */
data class ChartSeries(
    val label: String,
    val color: Color,
    val points: List<ChartPoint>,
    val rightAxis: Boolean,
    val format: (Double) -> String,
)

private val shortDay = DateTimeFormatter.ofPattern("d MMM", Locale.UK)
private val longDay = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK)

/**
 * Several readings on one graph, each in its own colour. The left axis is for the first
 * left-axis series (such as weight) and the right axis for the rest (such as percentages),
 * because they use different scales. Tap or drag to read every value on that day.
 */
@Composable
fun MultiLineChart(
    series: List<ChartSeries>,
    modifier: Modifier = Modifier,
    height: Dp = 240.dp,
    leftPad: Dp = 64.dp,
    rightPad: Dp = 44.dp,
) {
    val c = Ex.colors
    val reduced = Ex.reducedMotion
    val feel = Ex.feel
    val view = LocalView.current
    val density = LocalDensity.current.density
    val measurer = rememberTextMeasurer()
    val labelStyle = Ex.type.bodySmall.copy(color = c.textMuted, fontSize = 12.sp, lineHeight = 14.sp)
    val tipStyle = Ex.type.bodySmall.copy(color = c.background, fontSize = 13.sp, lineHeight = 17.sp)
    val shown = series.filter { it.points.isNotEmpty() }
    if (shown.isEmpty()) {
        Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) { MutedText("Nothing logged yet") }
        return
    }

    val progress = remember { Animatable(0f) }
    LaunchedEffect(shown) {
        if (reduced) progress.snapTo(1f) else {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(if (feel.bouncy) 700 else 1100, easing = FastOutSlowInEasing))
        }
    }
    val days = shown.flatMap { s -> s.points.map { it.epochDay } }.distinct().sorted()
    var selectedDay by remember(shown) { mutableStateOf<Long?>(null) }
    val minDay = days.first()
    val maxDay = days.last()
    fun xFrac(day: Long) = if (maxDay == minDay) 0.5f else (day - minDay).toFloat() / (maxDay - minDay)

    fun range(values: List<Double>): Pair<Double, Double>? {
        if (values.isEmpty()) return null
        var lo = values.min()
        var hi = values.max()
        if (hi - lo < 1e-9) { lo -= 1; hi += 1 }
        val pad = (hi - lo) * 0.1
        return (lo - pad) to (hi + pad)
    }
    val left = range(shown.filter { !it.rightAxis }.flatMap { s -> s.points.map { it.value } })
    val right = range(shown.filter { it.rightAxis }.flatMap { s -> s.points.map { it.value } })
    val leftFormat = shown.firstOrNull { !it.rightAxis }?.format
    val rightFormat = shown.firstOrNull { it.rightAxis }?.format

    fun nearestDay(x: Float, width: Float): Long {
        val l = leftPad.value * density
        val r = width - rightPad.value * density
        return days.minBy { abs(l + xFrac(it) * (r - l) - x) }
    }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .pointerInput(shown) {
                detectTapGestures { o ->
                    val d = nearestDay(o.x, size.width.toFloat())
                    selectedDay = if (selectedDay == d) null else d
                    Haptics.tick(view)
                }
            }
            .pointerInput(shown) {
                detectHorizontalDragGestures { change, _ ->
                    val d = nearestDay(change.position.x, size.width.toFloat())
                    if (d != selectedDay) {
                        selectedDay = d
                        Haptics.tick(view)
                    }
                }
            },
    ) {
        val l = leftPad.toPx()
        val r = size.width - rightPad.toPx()
        val t = 14.dp.toPx()
        val b = size.height - 22.dp.toPx()
        fun x(day: Long) = l + xFrac(day) * (r - l)
        fun y(v: Double, rng: Pair<Double, Double>) = b - ((v - rng.first) / (rng.second - rng.first)).toFloat() * (b - t)

        // Grid with left and right labels
        for (i in 0..2) {
            val frac = i / 2f
            val yy = b - frac * (b - t)
            drawLine(c.outline.copy(alpha = 0.5f), Offset(l, yy), Offset(r, yy), strokeWidth = 1.dp.toPx())
            if (left != null && leftFormat != null) {
                val v = left.first + (left.second - left.first) * frac
                val tl = measurer.measure(leftFormat(v), labelStyle, maxLines = 1)
                drawText(tl, topLeft = Offset((l - tl.size.width - 6.dp.toPx()).coerceAtLeast(0f), yy - tl.size.height / 2))
            }
            if (right != null && rightFormat != null) {
                val v = right.first + (right.second - right.first) * frac
                val tr = measurer.measure(rightFormat(v), labelStyle, maxLines = 1)
                drawText(tr, topLeft = Offset(r + 6.dp.toPx(), yy - tr.size.height / 2))
            }
        }
        val first = measurer.measure(LocalDate.ofEpochDay(minDay).format(shortDay), labelStyle)
        drawText(first, topLeft = Offset(l, b + 4.dp.toPx()))
        if (maxDay != minDay) {
            val last = measurer.measure(LocalDate.ofEpochDay(maxDay).format(shortDay), labelStyle)
            drawText(last, topLeft = Offset(r - last.size.width, b + 4.dp.toPx()))
        }

        // Lines, drawn in
        shown.forEach { s ->
            val rng = (if (s.rightAxis) right else left) ?: return@forEach
            val pts = s.points.sortedBy { it.epochDay }
            if (pts.size > 1) {
                val path = Path()
                pts.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p.epochDay), y(p.value, rng)) else path.lineTo(x(p.epochDay), y(p.value, rng)) }
                val measure = PathMeasure()
                measure.setPath(path, false)
                val partial = Path()
                measure.getSegment(0f, measure.length * progress.value, partial, true)
                drawPath(partial, s.color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                if (progress.value > 0f && progress.value < 1f) {
                    val nib = measure.getPosition(measure.length * progress.value)
                    drawCircle(s.color.copy(alpha = 0.25f), radius = 8.dp.toPx(), center = nib)
                    drawCircle(s.color, radius = 4.dp.toPx(), center = nib)
                }
            }
            pts.forEach { p ->
                if (pts.size == 1 || xFrac(p.epochDay) <= progress.value + 0.001f) {
                    drawCircle(c.surface, radius = 4.5.dp.toPx(), center = Offset(x(p.epochDay), y(p.value, rng)))
                    drawCircle(s.color, radius = 3.dp.toPx(), center = Offset(x(p.epochDay), y(p.value, rng)))
                }
            }
        }

        // Reading a day: every value on it
        selectedDay?.let { day ->
            val px = x(day)
            drawLine(c.textMuted, Offset(px, t), Offset(px, b), strokeWidth = 1.dp.toPx())
            val lines = listOf(LocalDate.ofEpochDay(day).format(longDay)) + shown.mapNotNull { s ->
                s.points.lastOrNull { it.epochDay == day }?.let { "${s.label} ${s.format(it.value)}" }
            }
            val tip = measurer.measure(lines.joinToString("\n"), tipStyle)
            val w = tip.size.width + 16.dp.toPx()
            val h = tip.size.height + 10.dp.toPx()
            val bx = (px - w / 2).coerceIn(0f, size.width - w)
            drawRoundRect(c.text, Offset(bx, 0f), Size(w, h), CornerRadius(8.dp.toPx()))
            drawText(tip, topLeft = Offset(bx + 8.dp.toPx(), 5.dp.toPx()))
        }
    }
}
