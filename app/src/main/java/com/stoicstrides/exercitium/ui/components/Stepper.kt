package com.stoicstrides.exercitium.ui.components

import com.stoicstrides.exercitium.ui.glass.plate
import com.stoicstrides.exercitium.ui.glass.Pane
import com.stoicstrides.exercitium.ui.glass.LocalGlass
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
import androidx.compose.ui.semantics.clearAndSetSemantics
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

/** Each digit rolls to its new value like an odometer: up when the number rises, down when it falls. */
@Composable
fun RollingNumber(
    value: Double,
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Ex.type.number,
    color: Color = Ex.colors.text,
) {
    val reduced = Ex.reducedMotion
    val feel = Ex.feel
    Row(modifier.clearAndSetSemantics { contentDescription = text }) {
        text.forEachIndexed { i, ch ->
            // Counted from the right, so units stay units when a digit is added.
            androidx.compose.runtime.key(text.length - i) {
                AnimatedContent(
                    targetState = RollState(value, ch),
                    contentKey = { it.char },
                    transitionSpec = {
                        if (reduced) {
                            fadeIn(tween(Motion.QUICK)) togetherWith fadeOut(tween(Motion.QUICK))
                        } else {
                            val up = targetState.value >= initialState.value
                            val enter = slideInVertically(feel.settle()) { h -> if (up) h else -h } + fadeIn(tween(Motion.QUICK))
                            val exit = slideOutVertically(feel.settle()) { h -> if (up) -h else h } + fadeOut(tween(Motion.QUICK))
                            (enter togetherWith exit).using(SizeTransform(clip = true))
                        }
                    },
                    contentAlignment = Alignment.Center,
                    label = "rollingDigit",
                ) { state ->
                    Text(state.char.toString(), style = style, color = color)
                }
            }
        }
    }
}

private data class RollState(val value: Double, val char: Char)

@Composable
fun StepButton(symbol: String, description: String, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 64.dp, onStep: () -> Unit) {
    val c = Ex.colors
    val view = LocalView.current
    val reduced = Ex.reducedMotion
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduced) 0.86f else 1f,
        animationSpec = Ex.feel.press,
        label = "stepScale",
    )
    val step by rememberUpdatedState(onStep)
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .plate(CircleShape, if (LocalGlass.current != null) c.accent else c.accentSoft, if (LocalGlass.current != null) Pane.WELL else Pane.RAISED, c.outline, Ex.shapes.cardBorder, press = { (1f - scale) / 0.14f })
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
        Text(symbol, style = Ex.type.number.copy(fontSize = 34.sp, lineHeight = 34.sp), color = if (LocalGlass.current != null) c.text else c.accent)
    }
}
