@file:OptIn(ExperimentalSharedTransitionApi::class)

package com.stoicstrides.exercitium.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.Motion

val LocalShared = staticCompositionLocalOf<SharedTransitionScope?> { null }

/**
 * Two things with the same [key] on two pages are the same thing to the eye: opening a card grows it
 * into its page, and going back shrinks the page into the card.
 */
@Composable
fun Modifier.sharedCard(key: String, page: AnimatedVisibilityScope): Modifier {
    val shared = LocalShared.current
    if (shared == null || Ex.reducedMotion) return this
    val feel = Ex.feel
    val shape = Ex.shapes.card
    return with(shared) {
        this@sharedCard.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = page,
            enter = fadeIn(tween(Motion.MEDIUM)),
            exit = fadeOut(tween(Motion.MEDIUM)),
            boundsTransform = BoundsTransform { _, _ -> feel.slide() },
            resizeMode = SharedTransitionScope.ResizeMode.ScaleToBounds(ContentScale.FillWidth, Alignment.TopCenter),
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
    }
}
