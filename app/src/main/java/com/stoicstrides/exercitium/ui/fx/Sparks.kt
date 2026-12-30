package com.stoicstrides.exercitium.ui.fx

import com.stoicstrides.exercitium.data.settings.ThemeFamily
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Confetti: hearts and paper for Candy pink, gold leaf and stars for Dark academia, bubbles for Abyss, pearls for Ribbon. Positions are in dp. */
class Sparks(private val family: ThemeFamily, private val colors: List<Color>, private val glass: Boolean = false) {
    private enum class Shape { DOT, STAR, LEAF, HEART, PAPER, DROP }
    private class Bit(
        var x: Float, var y: Float, var vx: Float, var vy: Float, val life: Float, val r: Float,
        val color: Color, val shape: Shape, val gravity: Float, var angle: Float, val spin: Float, var flip: Float, var age: Float = 0f,
    )

    private val bits = ArrayList<Bit>()
    private val rnd = Random(System.nanoTime())
    private val candy = family.soft

    // In glass, most of it is drops of the same stuff, with a little of each theme's own among them.
    private val shapes = if (family == ThemeFamily.ABYSS) listOf(Shape.DROP, Shape.DROP, Shape.DOT) else if (family == ThemeFamily.RIBBON) listOf(Shape.DROP, Shape.DROP, Shape.HEART, Shape.PAPER) else if (glass) listOf(Shape.DROP, Shape.DROP, Shape.DROP, if (candy) Shape.HEART else Shape.STAR) else if (candy) listOf(Shape.HEART, Shape.PAPER, Shape.DOT, Shape.HEART, Shape.STAR) else listOf(Shape.STAR, Shape.LEAF, Shape.DOT, Shape.STAR)
    val isEmpty: Boolean get() = bits.isEmpty()

    /** Throws [n] pieces out from a point, around [direction] (radians, 0 is right) and within [spread]. */
    fun burst(n: Int, x: Float, y: Float, speed: Float, direction: Float, spread: Float) = repeat(n) {
        val a = direction + (rnd.nextFloat() - 0.5f) * spread
        val s = speed * (0.35f + rnd.nextFloat() * 0.8f)
        add(x, y, cos(a) * s, sin(a) * s, 0.9f + rnd.nextFloat() * 0.8f)
    }

    /** One piece falling in from the top. */
    fun drop(width: Float) = add(rnd.nextFloat() * width, -20f, (rnd.nextFloat() - 0.5f) * 80f, 80f + rnd.nextFloat() * 160f, 2.4f, gravity = 190f)

    /** Chalk or sugar knocked out from under a plate. */
    fun dust(left: Float, right: Float, y: Float, color: Color) = repeat(12) { i ->
        val side = if (i % 2 == 0) -1 else 1
        bits += Bit(
            if (side < 0) left else right, y, side * (60f + rnd.nextFloat() * 200f), -rnd.nextFloat() * 150f, 0.35f + rnd.nextFloat() * 0.3f,
            2f + rnd.nextFloat() * 4f, color, Shape.DOT, 520f, 0f, 0f, 0f,
        )
    }

    private fun add(x: Float, y: Float, vx: Float, vy: Float, life: Float, gravity: Float = if (family == ThemeFamily.ABYSS) 90f else if (candy) 760f else 520f) {
        bits += Bit(
            x, y, vx, vy, life, 6f + rnd.nextFloat() * 9f, colors[rnd.nextInt(colors.size)], shapes[rnd.nextInt(shapes.size)], gravity,
            rnd.nextFloat() * 360f, (rnd.nextFloat() - 0.5f) * 520f, rnd.nextFloat() * 6f,
        )
    }

    fun step(dt: Float) {
        bits.forEach { b ->
            b.age += dt
            b.vy += b.gravity * dt
            b.vx *= 1 - 1.1f * dt
            b.x += b.vx * dt
            b.y += b.vy * dt
            b.angle += b.spin * dt
            b.flip += 7 * dt
        }
        bits.removeAll { it.age >= it.life }
    }

    fun DrawScope.draw() = bits.forEach { b ->
        val r = b.r * density
        val at = Offset(b.x * density, b.y * density)
        val alpha = ((b.life - b.age) * 2.5f).coerceIn(0f, 1f)
        if (b.shape == Shape.DOT) {
            drawCircle(b.color, r * 0.5f, at, alpha)
        } else if (b.shape == Shape.DROP) {
            drop(at, r * 0.8f, b.color, alpha, b.vx, b.vy)
        } else withTransform({
            translate(at.x, at.y)
            rotate(b.angle, Offset.Zero)
            // Turning over as it falls.
            scale(0.25f + 0.75f * abs(cos(b.flip)), 1f, Offset.Zero)
        }) {
            when (b.shape) {
                Shape.PAPER -> drawRect(b.color, Offset(-r * 0.45f, -r * 0.8f), Size(r * 0.9f, r * 1.6f), alpha)
                Shape.LEAF -> with(LEAF) { stamp(Offset.Zero, r, b.color, alpha) }
                Shape.HEART -> with(HEART) { stamp(Offset.Zero, r, b.color, alpha) }
                else -> with(STAR) { stamp(Offset.Zero, r, b.color, alpha) }
            }
        }
    }

    private companion object {
        val LEAF = Stamp(1.25f) { leaf(it) }
        val HEART = Stamp(1.35f) { heart(it) }
        val STAR = Stamp(1.35f) { star(it) }

        private fun leaf(r: Float) = Path().apply {
            moveTo(0f, -r * 1.2f)
            quadraticTo(r, 0f, 0f, r * 1.2f)
            quadraticTo(-r, 0f, 0f, -r * 1.2f)
            close()
        }

        private fun heart(r: Float) = Path().apply {
            moveTo(0f, r)
            cubicTo(-r * 1.7f, -r * 0.2f, -r * 0.8f, -r * 1.3f, 0f, -r * 0.4f)
            cubicTo(r * 0.8f, -r * 1.3f, r * 1.7f, -r * 0.2f, 0f, r)
            close()
        }

        private fun star(r: Float) = Path().apply {
            moveTo(0f, -r * 1.3f)
            for (i in 0 until 4) {
                val a = i * PI.toFloat() / 2
                quadraticTo(sin(a + 0.785f) * r * 0.22f, -cos(a + 0.785f) * r * 0.22f, sin(a + 1.5708f) * r * 1.3f, -cos(a + 1.5708f) * r * 1.3f)
            }
            close()
        }
    }
}

/** A drop, drawn out along the way it's flying, with the light on its shoulder. [vx] and [vy] are in dp a second. */
internal fun DrawScope.drop(at: Offset, r: Float, color: Color, alpha: Float, vx: Float = 0f, vy: Float = 0f) {
    if (r <= 0f || alpha <= 0f) return
    val speed = (kotlin.math.hypot(vx, vy) / 900f).coerceAtMost(0.6f)
    withTransform({
        translate(at.x, at.y)
        rotate(kotlin.math.atan2(vy, vx) * 180f / PI.toFloat(), Offset.Zero)
        scale(1f + speed, 1f - speed * 0.4f, Offset.Zero)
    }) {
        drawCircle(color, r, Offset.Zero, alpha * 0.62f)
        drawCircle(Color.White, r * 0.93f, Offset.Zero, alpha * 0.5f, style = androidx.compose.ui.graphics.drawscope.Stroke(r * 0.13f))
    }
    drawCircle(Color.White, r * 0.24f, at - Offset(r * 0.3f, r * 0.36f), alpha * 0.95f)
}
