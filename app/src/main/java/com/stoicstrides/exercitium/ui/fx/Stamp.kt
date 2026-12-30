package com.stoicstrides.exercitium.ui.fx

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

/**
 * A small shape painted once, in white, then stamped in any colour and size. Dozens of little curved shapes drawn
 * straight by the graphics chip every frame brought down Android 16's emulator, and this is less work for a phone too.
 * [shape] is given a radius and draws round the middle, reaching no further than [reach] times that radius.
 */
internal class Stamp(private val reach: Float, shape: (Float) -> Path) {
    private val picture: ImageBitmap by lazy {
        ImageBitmap(SIZE, SIZE).also {
            val canvas = Canvas(it)
            canvas.translate(SIZE / 2f, SIZE / 2f)
            canvas.drawPath(shape((SIZE / 2f - 2f) / reach), Paint().apply { color = Color.White; isAntiAlias = true })
        }
    }

    fun DrawScope.stamp(at: Offset, r: Float, color: Color, alpha: Float = 1f) {
        val side = (2 * r * reach * SIZE / (SIZE - 4f)).roundToInt()
        if (side < 1 || alpha <= 0f) return
        drawImage(
            picture, IntOffset.Zero, IntSize(SIZE, SIZE), IntOffset((at.x - side / 2f).roundToInt(), (at.y - side / 2f).roundToInt()), IntSize(side, side),
            alpha = alpha.coerceIn(0f, 1f), colorFilter = ColorFilter.tint(color), filterQuality = FilterQuality.Medium,
        )
    }

    private companion object {
        const val SIZE = 144
    }
}
