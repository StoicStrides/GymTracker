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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stoicstrides.exercitium.domain.ChartPoint
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.Haptics
import com.stoicstrides.exercitium.ui.theme.gold
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val dayFormat = DateTimeFormatter.ofPattern("d MMM", Locale.UK)
private val fullDayFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK)

/**
 * A line graph that draws itself in. Tap or drag to read a point. An optional goal is a dashed line.
 * Values are plotted as stored; [format] turns them into labels in the person's units.
 */
@Composable
fun LineChart(
    points: List<ChartPoint>,
    goal: Double?,
    format: (Double) -> String,
    modifier: Modifier = Modifier,
    height: Dp = 200.dp,
    emptyText: String = "Nothing logged yet",
    /** The point to mark in gold (such as your best), which clicks firmly as a finger passes it. */
    best: Int? = null,
    leftPad: Dp = 64.dp,
) {
    val c = Ex.colors
    val reduced = Ex.reducedMotion
    val feel = Ex.feel
    val gold = c.gold(Ex.family)
    val view = LocalView.current
    val measurer = rememberTextMeasurer()
    val labelStyle = Ex.type.bodySmall.copy(color = c.textMuted, fontSize = 12.sp, lineHeight = 14.sp)
    val tipStyle = Ex.type.bodySmall.copy(color = c.background, fontSize = 13.sp, lineHeight = 15.sp)

    if (points.isEmpty()) {
        Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) { MutedText(emptyText) }
        return
    }

    val progress = remember { Animatable(0f) }
    LaunchedEffect(points) {
        if (reduced) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            // Dark academia writes it out like a pen; Candy pink zips across.
            progress.animateTo(1f, tween(if (feel.bouncy) 650 else 1050, easing = FastOutSlowInEasing))
        }
    }
    var selected by remember(points) { mutableStateOf<Int?>(null) }

    val rightPad = 14.dp
    val topPad = 26.dp
    val bottomPad = 22.dp

    val minDay = points.minOf { it.epochDay }
    val maxDay = points.maxOf { it.epochDay }
    fun xFraction(i: Int): Float = when {
        points.size == 1 -> 0.5f
        maxDay == minDay -> i / (points.size - 1f)
        else -> (points[i].epochDay - minDay).toFloat() / (maxDay - minDay)
    }
    val values = points.map { it.value } + listOfNotNull(goal)
    var lo = values.min()
    var hi = values.max()
    if (hi - lo < 1e-9) {
        lo -= 1.0
        hi += 1.0
    }
    val pad = (hi - lo) * 0.08
    lo -= pad
    hi += pad

    fun nearest(x: Float, width: Float): Int {
        val l = leftPad.value * view.resources.displayMetrics.density
        val r = width - rightPad.value * view.resources.displayMetrics.density
        return points.indices.minBy { abs(l + xFraction(it) * (r - l) - x) }
    }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .pointerInput(points) {
                detectTapGestures { o ->
                    val i = nearest(o.x, size.width.toFloat())
                    selected = if (selected == i) null else i
                    if (i == best) Haptics.firm(view) else Haptics.tick(view)
                }
            }
            .pointerInput(points) {
                detectHorizontalDragGestures { change, _ ->
                    val i = nearest(change.position.x, size.width.toFloat())
                    if (i != selected) {
                        // Even a fast finger feels the best one go by.
                        val from = selected ?: i
                        val passed = best != null && best in minOf(from, i)..maxOf(from, i) && best != from
                        selected = i
                        if (passed) Haptics.firm(view) else Haptics.tick(view)
                    }
                }
            },
    ) {
        val l = leftPad.toPx()
        val r = size.width - rightPad.toPx()
        val t = topPad.toPx()
        val b = size.height - bottomPad.toPx()
        fun x(i: Int) = l + xFraction(i) * (r - l)
        fun y(v: Double) = (b - ((v - lo) / (hi - lo)).toFloat() * (b - t))

        // Grid and value labels
        listOf(lo + pad, (lo + hi) / 2, hi - pad).forEach { v ->
            val yy = y(v)
            drawLine(c.outline.copy(alpha = 0.5f), Offset(l, yy), Offset(r, yy), strokeWidth = 1.dp.toPx())
            val text = measurer.measure(format(v), labelStyle, maxLines = 1)
            drawText(text, topLeft = Offset((l - text.size.width - 8.dp.toPx()).coerceAtLeast(0f), yy - text.size.height / 2))
        }
        // Date labels
        val first = measurer.measure(LocalDate.ofEpochDay(minDay).format(dayFormat), labelStyle)
        drawText(first, topLeft = Offset(l, b + 4.dp.toPx()))
        if (maxDay != minDay) {
            val last = measurer.measure(LocalDate.ofEpochDay(maxDay).format(dayFormat), labelStyle)
            drawText(last, topLeft = Offset(r - last.size.width, b + 4.dp.toPx()))
        }

        // Goal
        if (goal != null) {
            val gy = y(goal)
            drawLine(
                c.selection,
                Offset(l, gy),
                Offset(r, gy),
                strokeWidth = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 6.dp.toPx())),
            )
            val label = measurer.measure("Goal ${format(goal)}", labelStyle.copy(color = c.text))
            drawText(label, topLeft = Offset(r - label.size.width, gy - label.size.height - 2.dp.toPx()))
        }

        // The line, drawn in
        val path = Path()
        points.indices.forEach { i -> if (i == 0) path.moveTo(x(i), y(points[i].value)) else path.lineTo(x(i), y(points[i].value)) }
        val measure = PathMeasure()
        measure.setPath(path, false)
        val partial = Path()
        if (points.size > 1) {
            measure.getSegment(0f, measure.length * progress.value, partial, true)
            drawPath(partial, c.accent, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        points.indices.forEach { i ->
            // Each point pops up as the line reaches it.
            val since = if (points.size == 1) progress.value else (progress.value - xFraction(i)) / 0.08f
            if (since > 0f || progress.value >= 1f) {
                val k = if (progress.value >= 1f) 1f else since.coerceIn(0f, 1f).let { if (feel.bouncy) it + 0.5f * kotlin.math.sin(it * Math.PI.toFloat()) else it }
                val at = Offset(x(i), y(points[i].value))
                val top = i == best
                if (top) drawCircle(gold.copy(alpha = 0.3f), radius = 9.dp.toPx() * k, center = at)
                drawCircle(c.surface, radius = 5.dp.toPx() * k, center = at)
                drawCircle(if (top) gold else c.accent, radius = (if (top) 4.5f else 3.5f).dp.toPx() * k, center = at)
            }
        }
        // The nib, while it's still writing.
        if (points.size > 1 && progress.value > 0f && progress.value < 1f) {
            val nib = measure.getPosition(measure.length * progress.value)
            drawCircle(c.accent.copy(alpha = 0.25f), radius = 9.dp.toPx(), center = nib)
            drawCircle(c.accent, radius = 4.5.dp.toPx(), center = nib)
        }

        // Reading a point
        selected?.let { i ->
            val px = x(i)
            val py = y(points[i].value)
            drawLine(c.textMuted, Offset(px, t), Offset(px, b), strokeWidth = 1.dp.toPx())
            drawCircle(c.accent, radius = 6.dp.toPx(), center = Offset(px, py))
            val tip = measurer.measure(
                "${LocalDate.ofEpochDay(points[i].epochDay).format(fullDayFormat)} · ${format(points[i].value)}" + if (i == best) " · best" else "",
                tipStyle,
                maxLines = 1,
            )
            val w = tip.size.width + 16.dp.toPx()
            val h = tip.size.height + 8.dp.toPx()
            val bx = (px - w / 2).coerceIn(0f, size.width - w)
            drawRoundRect(c.text, Offset(bx, 0f), Size(w, h), CornerRadius(8.dp.toPx()))
            drawText(tip, topLeft = Offset(bx + 8.dp.toPx(), 4.dp.toPx()))
        }
    }
}
