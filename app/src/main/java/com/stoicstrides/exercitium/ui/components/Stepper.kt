package com.stoicstrides.exercitium.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.Haptics
import com.stoicstrides.exercitium.ui.theme.Motion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Minus / value / plus. Tap the value to type it on a number pad instead.
 * Holding a button repeats, speeding up the longer it is held.
 */
@Composable
fun NumberStepper(
    value: Double,
    text: String,
    unit: String,
    onStep: (Int) -> Unit,
    onTapValue: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
) {
    val c = Ex.colors
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        StepButton(symbol = "−", description = "Decrease ${label ?: ""}".trim()) { onStep(-1) }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClickLabel = "Type a value") { onTapValue() }
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (label != null) MutedText(label)
            RollingNumber(value = value, text = text)
            MutedText(unit)
        }
        StepButton(symbol = "+", description = "Increase ${label ?: ""}".trim()) { onStep(1) }
    }
}

/** Numbers roll up when they rise and down when they fall, like an odometer. */
@Composable
fun RollingNumber(
    value: Double,
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Ex.type.number,
    color: Color = Ex.colors.text,
) {
    val reduced = Ex.reducedMotion
    AnimatedContent(
        targetState = RollState(value, text),
        transitionSpec = {
            if (reduced) {
                fadeIn(tween(Motion.QUICK)) togetherWith fadeOut(tween(Motion.QUICK))
            } else {
                val up = targetState.value >= initialState.value
                val enter = slideInVertically(tween(Motion.MEDIUM)) { h -> if (up) h else -h } +
                    fadeIn(tween(Motion.MEDIUM))
                val exit = slideOutVertically(tween(Motion.MEDIUM)) { h -> if (up) -h else h } +
                    fadeOut(tween(Motion.QUICK))
                (enter togetherWith exit).using(SizeTransform(clip = true))
            }
        },
        contentAlignment = Alignment.Center,
        modifier = modifier,
        label = "rollingNumber",
    ) { state ->
        Text(state.text, style = style, color = color)
    }
}

private data class RollState(val value: Double, val text: String)

@Composable
private fun StepButton(symbol: String, description: String, onStep: () -> Unit) {
    val c = Ex.colors
    val view = LocalView.current
    val reduced = Ex.reducedMotion
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduced) 0.86f else 1f,
        animationSpec = Motion.press,
        label = "stepScale",
    )
    val step by rememberUpdatedState(onStep)
    Box(
        modifier = Modifier
            .size(64.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(c.accentSoft)
            .border(Ex.shapes.cardBorder, c.outline, CircleShape)
            .semantics {
                role = Role.Button
                contentDescription = description
                onClick(action = {
                    step()
                    true
                })
            }
            .pointerInput(Unit) {
                coroutineScope {
                    detectTapGestures(onPress = {
                        pressed = true
                        Haptics.tick(view)
                        step()
                        val repeater = launch {
                            delay(420)
                            var interval = 120L
                            while (isActive) {
                                Haptics.tick(view)
                                step()
                                delay(interval)
                                interval = (interval - 10).coerceAtLeast(45L)
                            }
                        }
                        tryAwaitRelease()
                        repeater.cancel()
                        pressed = false
                    })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, style = Ex.type.number.copy(fontSize = 34.sp, lineHeight = 34.sp), color = c.accent)
    }
}
