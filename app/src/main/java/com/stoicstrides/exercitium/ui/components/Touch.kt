package com.stoicstrides.exercitium.ui.components

import com.stoicstrides.exercitium.ui.glass.fade
import com.stoicstrides.exercitium.ui.glass.LocalGlass
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.stoicstrides.exercitium.ui.theme.Buzz
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.Motion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The stock controls, with the app's own touch: they sink when pressed and answer with a vibration.

@Composable
fun IconButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val scale by rememberPressScale(interaction, 0.82f)
    androidx.compose.material3.IconButton(
        onClick = {
            Buzz.press()
            onClick()
        },
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        enabled = enabled,
        interactionSource = interaction,
        content = content,
    )
}

@Composable
fun DropdownMenuItem(text: @Composable () -> Unit, onClick: () -> Unit) = androidx.compose.material3.DropdownMenuItem(
    text = text,
    onClick = {
        Buzz.press()
        onClick()
    },
)

@Composable
fun Switch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) = com.stoicstrides.exercitium.ui.glass.Switch(
    checked = checked,
    onCheckedChange = {
        Buzz.firm()
        onCheckedChange(it)
    },
    modifier = modifier,
    enabled = enabled,
)

/**
 * Drag a row left to delete it. It clicks when it's far enough; letting go sooner puts it back.
 * Whoever deletes it should offer Undo.
 */
@Composable
fun SwipeToDelete(onDelete: () -> Unit, shape: Shape, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) {
    val c = Ex.colors
    val feel = Ex.feel
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var over by remember { mutableStateOf(false) }
    val delete by rememberUpdatedState(onDelete)
    Box(modifier.clip(shape).then(if (offset.value < 0f) Modifier.background(c.danger) else Modifier)) {
        if (offset.value < 0f) {
            Text(
                if (over) "Let go" else "Delete",
                style = Ex.type.label,
                color = c.surface,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 18.dp),
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = offset.value }
                .then(
                    if (!enabled) Modifier else Modifier.pointerInput(Unit) {
                        val far = 110.dp.toPx()
                        var x = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { x = offset.value },
                            onDragEnd = {
                                scope.launch {
                                    if (over) {
                                        Buzz.delete()
                                        delete()
                                        offset.animateTo(-size.width.toFloat(), tween(Motion.QUICK))
                                        // Still here a moment later? Then it wasn't deleted, so put it back.
                                        delay(600)
                                        over = false
                                        offset.animateTo(0f, feel.slide())
                                    } else {
                                        offset.animateTo(0f, feel.slide())
                                    }
                                }
                            },
                            onDragCancel = {
                                over = false
                                scope.launch { offset.animateTo(0f, feel.slide()) }
                            },
                        ) { change, amount ->
                            change.consume()
                            x = (x + amount).coerceAtMost(0f)
                            if ((x < -far) != over) {
                                over = !over
                                if (over) Buzz.firm() else Buzz.tick()
                            }
                            scope.launch { offset.snapTo(x) }
                        }
                    },
                ),
        ) { content() }
    }
}

/** Rows and cards rising into place one after another as a page opens. */
fun Modifier.riseIn(index: Int, key: Any? = Unit): Modifier = composed {
    if (Ex.reducedMotion) return@composed this
    val feel = Ex.feel
    val glassy = LocalGlass.current != null
    val at = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        delay(index.coerceAtMost(8) * 32L)
        at.animateTo(1f, feel.settle())
    }
    graphicsLayer {
        val v = at.value
        fade(v.coerceIn(0f, 1f), glassy)
        translationY = (1f - v) * 18.dp.toPx()
    }
}
