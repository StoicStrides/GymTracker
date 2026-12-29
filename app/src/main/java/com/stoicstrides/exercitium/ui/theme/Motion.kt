package com.stoicstrides.exercitium.ui.theme

import android.view.View
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Motion is strong but quick (about 150 to 300 ms) and never blocks the next tap.
 * When the phone's "Remove animations" setting is on, [LocalReducedMotion] is true and
 * decorative motion is replaced by short fades or nothing.
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

/**
 * How things move in each theme. Dark academia is weighty: things sink and settle.
 * Candy pink is jelly: things squash, overshoot and wobble back.
 */
class Feel(candy: Boolean, val glass: Boolean = false) {
    /** Glass is a liquid that has only just set, so in either theme it gives, overshoots and gathers itself again. */
    val bouncy: Boolean = candy || glass

    /** Buttons sinking and coming back. */
    val press: SpringSpec<Float> = if (glass) spring(0.42f, 480f) else if (bouncy) spring(0.36f, 620f) else spring(0.62f, 760f)
    /** How small a pressed button gets, as a share of its usual dip. */
    val dip: Float = if (glass) 1.35f else if (bouncy) 1.7f else 1f

    /** Things arriving: cards, days, points on a graph. */
    fun <T> settle(): SpringSpec<T> = if (glass) spring(0.6f, 300f) else if (bouncy) spring(0.52f, 380f) else spring(0.8f, 300f)

    /** Things following a finger or a value: plates, pins, dials. */
    fun <T> snap(): SpringSpec<T> = if (glass) spring(0.56f, 520f) else if (bouncy) spring(0.5f, 700f) else spring(0.72f, 700f)

    /** Pages and panels sliding. */
    fun <T> slide(): SpringSpec<T> = if (glass) spring(0.8f, 360f) else if (bouncy) spring(0.74f, 420f) else spring(0.9f, 420f)

    /** The timer ring's own spring: stiffness and drag. */
    val ringStiffness = if (glass) 130f else if (bouncy) 210f else 110f
    val ringDrag = if (glass) 10.5f else if (bouncy) 15f else 19f
}

val LocalFeel = staticCompositionLocalOf { Feel(false) }

object Motion {
    const val QUICK = 150
    const val MEDIUM = 220
    const val SLOW = 300

    fun <T> glide() = tween<T>(durationMillis = 260, easing = FastOutSlowInEasing)
    fun <T> fade() = tween<T>(durationMillis = QUICK)
}

/** The everyday vibrations, by the names the screens use. See [Buzz] for how they feel. */
object Haptics {
    /** Light tick for steppers and toggles. */
    fun tick(@Suppress("UNUSED_PARAMETER") view: View? = null) = Buzz.tick()

    /** Firm click for completing something, such as ticking off a set. */
    fun confirm(@Suppress("UNUSED_PARAMETER") view: View? = null) = Buzz.save()

    /** Ordinary button press. */
    fun press(@Suppress("UNUSED_PARAMETER") view: View? = null) = Buzz.press()

    /** A row or exercise picked up or put down. */
    fun firm(@Suppress("UNUSED_PARAMETER") view: View? = null) = Buzz.firm()
}
