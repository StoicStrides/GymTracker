package com.stoicstrides.exercitium.ui.glass

import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.CompositingStrategy
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.stoicstrides.exercitium.ui.theme.ThemeColors

/** Liquid glass is drawn by the graphics chip, in a way that came with Android 13. Tried once, so a phone that can't stays plain. */
val glassPossible: Boolean by lazy {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runCatching {
        RuntimeShader(spelling(PIECE))
        RuntimeShader(spelling(TUBE))
    }.isSuccess
}

/** The tests' graphics library is older than any phone that has glass, and spells one thing differently. */
internal var spelling: (String) -> String = { it }

/** What a surface is for, which decides how much of its own colour is in the glass. */
enum class Pane(val dark: Float, val light: Float, val frost: Float, val solid: Boolean = false) {
    /** Panels that hold text: frosted, so what's behind never gets in the way of reading. */
    CARD(0.44f, 0.30f, 1f),
    /** Smaller things on a panel. */
    RAISED(0.30f, 0.26f, 0.6f),
    /** Hardly there: tracks and wells. */
    WELL(0.34f, 0.10f, 0.4f),
    /** The colour that means "this one": buttons, gym days, the chosen plate. Text on it is white. */
    ACCENT(0.80f, 0.84f, 0f),
    /** A tint of any other colour, with that colour's own text on it. */
    TINT(0.86f, 0.86f, 0f),
    /** Not see-through at all: polished gold. */
    SOLID(1f, 1f, 0f, solid = true),
}

/** Everything the glass on screen has in common: what's behind it, and where the light comes from. */
@Stable
class GlassRoom internal constructor(val backdrop: Bitmap, val dark: Boolean, internal val piece: GlassShader, internal val tube: GlassShader) {
    /** Which way the light is, as seen on the screen. Follows the phone as it's tilted. */
    var sun by mutableStateOf(SUN)

    companion object {
        val SUN = Offset(-0.5524f, -0.8336f)

        /** Null if this phone turns out not to be able to draw it, and then everything stays plain. */
        fun create(backdrop: Bitmap, dark: Boolean): GlassRoom? {
            if (Build.VERSION.SDK_INT < 33) return null
            val sharp = BitmapShader(backdrop, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            // Halved again and again, which blurs it evenly and leaves something tiny.
            var small = backdrop
            repeat(4) { small = Bitmap.createScaledBitmap(small, (small.width / 2).coerceAtLeast(2), (small.height / 2).coerceAtLeast(2), true) }
            val soft = BitmapShader(small, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                filterMode = BitmapShader.FILTER_MODE_LINEAR
                setLocalMatrix(Matrix().apply { setScale(backdrop.width / small.width.toFloat(), backdrop.height / small.height.toFloat()) })
            }
            return GlassRoom(backdrop, dark, GlassShader.create(PIECE, sharp, soft) ?: return null, GlassShader.create(TUBE, sharp, soft) ?: return null)
        }
    }
}

/** Null when liquid glass is off. */
val LocalGlass = staticCompositionLocalOf<GlassRoom?> { null }

internal class GlassShader private constructor(private val shader: Any) {
    private val paint = Paint()

    @RequiresApi(33)
    fun set(name: String, vararg v: Float) = (shader as RuntimeShader).setFloatUniform(name, v)

    @RequiresApi(33)
    fun colour(name: String, c: Color) = (shader as RuntimeShader).setFloatUniform(name, floatArrayOf(c.red, c.green, c.blue, 1f))

    fun paint(): Paint = paint.also { it.shader = null; it.shader = shader as Shader }

    companion object {
        @RequiresApi(33)
        fun create(source: String, sharp: BitmapShader, soft: BitmapShader): GlassShader? = runCatching {
            GlassShader(RuntimeShader(spelling(source)).apply {
                setInputShader("sharp", sharp)
                setInputShader("soft", soft)
            })
        }.getOrNull()
    }
}

/** Glass needs the graphics chip. Anything drawn into a picture without it gets the plain version. */
internal fun DrawScope.canGlow() = drawContext.canvas.nativeCanvas.isHardwareAccelerated

/** A colour deep enough for white words on it. */
fun Color.forWhite(): Color {
    var c = this
    var k = 0f
    while (ThemeColors.contrast(Color.White, c) < 5.0 && k < 0.7f) {
        k += 0.05f
        c = lerp(this, Color.Black, k)
    }
    return c
}

/**
 * One piece of glass. [at] is where this drawing's own corner is in the window, so the glass knows what
 * it's in front of. [press] is how hard it's being pushed, from 0 to 1.
 */
fun DrawScope.glass(
    room: GlassRoom, at: Offset, topLeft: Offset, size: Size, corner: Float, colour: Color, pane: Pane,
    press: Float = 0f, alpha: Float = 1f, shade: Float = 1f,
) {
    if (size.width < 1f || size.height < 1f) return
    val fill = if (pane == Pane.ACCENT) colour.forWhite() else colour
    val amount = if (room.dark) pane.dark else pane.light
    val s = room.piece
    if (Build.VERSION.SDK_INT < 33 || !canGlow()) {
        drawRoundRect(fill, topLeft, size, androidx.compose.ui.geometry.CornerRadius(corner), alpha = alpha)
        return
    }
    s.set("size", size.width, size.height)
    s.set("bow", corner.coerceAtMost(size.minDimension / 2))
    s.set("dp", density)
    s.set("at", at.x + topLeft.x, at.y + topLeft.y)
    s.set("dark", if (room.dark) 1f else 0f)
    s.set("frost", pane.frost)
    s.set("solid", if (pane.solid) 1f else 0f)
    s.set("press", press.coerceIn(0f, 1f))
    s.set("sun", room.sun.x, room.sun.y)
    s.set("shade", shade)
    s.set("amount", amount * colour.alpha)
    s.colour("tint", fill.copy(alpha = 1f))
    val spare = 24.dp.toPx() * shade.coerceAtLeast(0.1f)
    val canvas = drawContext.canvas.nativeCanvas
    canvas.save()
    canvas.translate(topLeft.x, topLeft.y)
    canvas.drawRect(-spare, -spare, size.width + spare, size.height + spare, s.paint().also { it.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt() })
    canvas.restore()
}

/** The liquid in the ring's tube. */
class Liquid(
    /** How full, from 0 to 1. */
    val fill: Float,
    val colour: Color,
    /** What a whole turn already underneath is coloured, or null. */
    val under: Color?,
    /** Seconds, for the bubbles and the light swimming in it. */
    val time: Float,
    /** How much the end of it is rocking. */
    val slosh: Float,
    val glow: Float,
)

/** A round glass tube, [radius] to the middle of it and [half] from there to its wall. */
fun DrawScope.glassTube(room: GlassRoom, at: Offset, radius: Float, half: Float, liquid: Liquid) {
    val s = room.tube
    if (Build.VERSION.SDK_INT < 33 || !canGlow()) {
        drawCircle(lerp(liquid.colour, if (room.dark) Color.Black else Color.White, 0.7f), radius, style = androidx.compose.ui.graphics.drawscope.Stroke(half * 2))
        val box = Size(radius * 2, radius * 2)
        drawArc(liquid.colour, -90f, 360f * liquid.fill, false, Offset(center.x - radius, center.y - radius), box, style = androidx.compose.ui.graphics.drawscope.Stroke(half * 2))
        return
    }
    s.set("mid", center.x, center.y)
    s.set("ring", radius, half)
    s.set("dp", density)
    s.set("at", at.x, at.y)
    s.set("dark", if (room.dark) 1f else 0f)
    s.set("sun", room.sun.x, room.sun.y)
    s.set("fill", liquid.fill.coerceIn(0f, 1f), if (liquid.under != null) 1f else 0f, liquid.slosh.coerceIn(-1.5f, 1.5f), liquid.glow)
    s.set("time", liquid.time)
    s.colour("warm", liquid.colour)
    s.colour("below", liquid.under ?: liquid.colour)
    val far = radius + half + 34.dp.toPx()
    drawContext.canvas.nativeCanvas.drawRect(center.x - far, center.y - far, center.x + far, center.y + far, s.paint())
}

/**
 * A surface. Plainly a filled shape with an edge, or a piece of glass when that's switched on.
 * [press] is read while drawing, so pressing something never rebuilds the page.
 */
@Composable
fun Modifier.plate(
    shape: Shape, fill: Color, pane: Pane = Pane.CARD, edge: Color? = null, edgeWidth: Dp = 0.dp, press: (() -> Float)? = null,
): Modifier {
    val room = LocalGlass.current
    if (room == null) {
        val filled = clip(shape).background(fill)
        return if (edge != null && edgeWidth > 0.dp) filled.border(edgeWidth, edge, shape) else filled
    }
    if (fill.alpha < 0.02f) return clip(shape)
    val piece = this then PlateElement(room, shape, fill, pane, press) then Modifier.clip(shape)
    // Glass has its own edge, but an edge in the accent colour means "this one", and has to stay.
    return if (edge != null && edge == com.stoicstrides.exercitium.ui.theme.Ex.colors.accent && pane != Pane.ACCENT) piece.border(edgeWidth.coerceAtLeast(1.5.dp), edge, shape) else piece
}

private data class PlateElement(val room: GlassRoom, val shape: Shape, val fill: Color, val pane: Pane, val press: (() -> Float)?) : ModifierNodeElement<PlateNode>() {
    override fun create() = PlateNode(this)
    override fun update(node: PlateNode) {
        node.what = this
        node.invalidateDraw()
    }
}

private class PlateNode(var what: PlateElement) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    private var at = Offset.Zero

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val now = coordinates.positionInWindow()
        if (now == at) return
        at = now
        invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        val corner = (what.shape.createOutline(size, layoutDirection, this) as? Outline.Rounded)?.roundRect?.topLeftCornerRadius?.x ?: 0f
        glass(what.room, at, Offset.Zero, size, corner, what.fill, what.pane, what.press?.invoke() ?: 0f)
        drawContent()
    }
}

/** Fades a layer. Glass has shadows that reach past its edges, and fading it as one flat picture would cut them off. */
fun GraphicsLayerScope.fade(to: Float, glassy: Boolean) {
    alpha = to
    if (glassy) compositingStrategy = CompositingStrategy.ModulateAlpha
}

/** Keeps note of where something is in the window, for canvases that draw their own glass. */
class Place {
    var at by mutableStateOf(Offset.Zero)
        internal set
}

fun Modifier.notes(place: Place): Modifier = this then PlaceElement(place)

private data class PlaceElement(val place: Place) : ModifierNodeElement<PlaceNode>() {
    override fun create() = PlaceNode(place)
    override fun update(node: PlaceNode) {
        node.place = place
    }
}

private class PlaceNode(var place: Place) : Modifier.Node(), GlobalPositionAwareModifierNode {
    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        place.at = coordinates.positionInWindow()
    }
}
