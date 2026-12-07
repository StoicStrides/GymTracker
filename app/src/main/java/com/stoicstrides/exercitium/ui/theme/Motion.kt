package com.stoicstrides.exercitium.ui.theme

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Motion is strong but quick (about 150 to 300 ms) and never blocks the next tap.
 * When the phone's "Remove animations" setting is on, [LocalReducedMotion] is true and
 * decorative motion is replaced by short fades or nothing.
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

object Motion {
    const val QUICK = 150
    const val MEDIUM = 220
    const val SLOW = 300

    /** Bouncy press: buttons visibly sink, then spring back. */
    val press = spring<Float>(dampingRatio = 0.45f, stiffness = 700f)

    /** Rows and chips springing into place. */
    val popIn = spring<Float>(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)

    fun <T> glide() = tween<T>(durationMillis = 260, easing = FastOutSlowInEasing)
    fun <T> fade() = tween<T>(durationMillis = QUICK)
}

/** Haptics. These follow the phone's own touch-vibration setting. */
object Haptics {
    /** Light tick for steppers and toggles. */
    fun tick(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    /** Firm tick for completing something, such as ticking off a set. */
    fun confirm(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }

    /** Ordinary button press. */
    fun press(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }
}
