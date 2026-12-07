package com.stoicstrides.exercitium.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * A progress arc whose radius ripples gently, with the ripple travelling round the ring as
 * [phase] advances. Amplitude 0 draws a plain arc.
 */
fun DrawScope.drawWavyArc(
    color: Color,
    startDegrees: Float,
    sweepDegrees: Float,
    radius: Float,
    strokeWidth: Float,
    amplitude: Float,
    phase: Float,
    waves: Int = 7,
) {
    if (sweepDegrees <= 0f) return
    val c = Offset(size.width / 2, size.height / 2)
    val steps = (sweepDegrees / 2f).toInt().coerceAtLeast(2)
    val path = Path()
    for (i in 0..steps) {
        val deg = startDegrees + sweepDegrees * i / steps
        val rad = deg * PI.toFloat() / 180f
        val r = radius + amplitude * sin(waves * rad + phase)
        val x = c.x + r * cos(rad)
        val y = c.y + r * sin(rad)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(path, color, style = Stroke(strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
