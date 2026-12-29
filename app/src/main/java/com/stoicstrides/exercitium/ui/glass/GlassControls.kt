package com.stoicstrides.exercitium.ui.glass

import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SheetState
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.stoicstrides.exercitium.ui.theme.Ex
import kotlin.math.abs

// Dialogs, sheets, menus and switches: the stock ones, or glass when that's on.

@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    containerColor: Color = AlertDialogDefaults.containerColor,
) {
    val glassy = LocalGlass.current != null
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = if (glassy) modifier.plate(AlertDialogDefaults.shape, containerColor, Pane.CARD) else modifier,
        dismissButton = dismissButton,
        title = title,
        text = text,
        containerColor = if (glassy) Color.Transparent else containerColor,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModalBottomSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(),
    containerColor: Color = BottomSheetDefaults.ContainerColor,
    scrimColor: Color = BottomSheetDefaults.ScrimColor,
    content: @Composable ColumnScope.() -> Unit,
) {
    val room = LocalGlass.current
    // The glass has to move with what's in the sheet, so it's drawn from the inside, handle and all.
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = BottomSheetDefaults.ExpandedShape,
        containerColor = if (room != null) Color.Transparent else containerColor,
        contentColor = Ex.colors.text,
        scrimColor = scrimColor,
        dragHandle = if (room != null) null else ({ BottomSheetDefaults.DragHandle() }),
        contentWindowInsets = { if (room != null) WindowInsets(0) else BottomSheetDefaults.windowInsets },
    ) {
        if (room == null) {
            content()
        } else {
            val place = remember { Place() }
            Column(
                Modifier
                    .fillMaxWidth()
                    .notes(place)
                    // On past the bottom of the screen, so only the top corners are seen.
                    .drawBehind { glass(room, place.at, Offset.Zero, Size(size.width, size.height + 60.dp.toPx()), 28.dp.toPx(), containerColor, Pane.CARD) }
                    .windowInsetsPadding(BottomSheetDefaults.windowInsets),
            ) {
                BottomSheetDefaults.DragHandle(Modifier.align(Alignment.CenterHorizontally))
                content()
            }
        }
    }
}

@Composable
fun DropdownMenu(expanded: Boolean, onDismissRequest: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val glassy = LocalGlass.current != null
    androidx.compose.material3.DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = if (glassy) Modifier.plate(MenuDefaults.shape, Ex.colors.surfaceRaised, Pane.CARD) else Modifier,
        containerColor = if (glassy) Color.Transparent else MenuDefaults.containerColor,
        shadowElevation = if (glassy) 0.dp else MenuDefaults.ShadowElevation,
        content = content,
    )
}

/** A bead in a glass channel. It stretches as it crosses, like a drop being pulled along. */
@Composable
fun Switch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val room = LocalGlass.current
    if (room == null) {
        androidx.compose.material3.Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, enabled = enabled)
        return
    }
    val c = Ex.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val at by animateFloatAsState(if (checked) 1f else 0f, if (Ex.reducedMotion) snap() else Ex.feel.snap(), label = "switch")
    val held by animateFloatAsState(if (pressed && !Ex.reducedMotion) 1f else 0f, spring(0.6f, 700f), label = "switchHeld")
    val place = remember { Place() }
    Canvas(
        modifier
            .then(if (onCheckedChange == null) Modifier else Modifier.minimumInteractiveComponentSize())
            .graphicsLayer { fade(if (enabled) 1f else 0.45f, true) }
            .then(
                if (onCheckedChange == null) Modifier
                else Modifier.toggleable(value = checked, interactionSource = interaction, indication = null, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
            )
            .notes(place)
            .size(54.dp, 32.dp),
    ) {
        val on = at.coerceIn(0f, 1f)
        glass(room, place.at, Offset.Zero, size, size.height / 2, if (on > 0.5f) c.accent.copy(alpha = on) else lerp(c.background, c.outline, 0.4f), if (on > 0.5f) Pane.ACCENT else Pane.WELL, shade = 0.5f)
        val r = 12.dp.toPx() * (1f + 0.1f * held)
        // Fattest halfway across.
        val stretch = (1f - abs(on * 2f - 1f)) * 9.dp.toPx() + held * 3.dp.toPx()
        val x = 16.dp.toPx() + at * (size.width - 32.dp.toPx())
        val h = 2 * r - stretch * 0.25f
        glass(room, place.at, Offset(x - r - stretch / 2, size.height / 2 - h / 2), Size(2 * r + stretch, h), h / 2, Color.White.copy(alpha = 0.72f), Pane.TINT, shade = 0.5f)
    }
}

/** The two ends of a highlight that slides between choices, counted in choices. */
class Drop(val left: State<Float>, val right: State<Float>)

/** The front of the drop leaves first and the back catches up, so it stretches and then gathers itself. */
@Composable
fun rememberDrop(index: Int, plainDamping: Float = 0.68f, plainStiffness: Float = 520f): Drop {
    val glassy = LocalGlass.current != null
    val reduced = Ex.reducedMotion
    val before = remember { intArrayOf(index, 1) }
    if (before[0] != index) {
        before[1] = if (index > before[0]) 1 else -1
        before[0] = index
    }
    val front = if (glassy) spring<Float>(0.62f, 620f) else spring(plainDamping, plainStiffness)
    val back = if (glassy) spring<Float>(0.7f, 210f) else front
    val rightward = before[1] > 0
    val left = animateFloatAsState(index.toFloat(), if (reduced) snap() else if (rightward) back else front, label = "dropLeft")
    val right = animateFloatAsState(index + 1f, if (reduced) snap() else if (rightward) front else back, label = "dropRight")
    return Drop(left, right)
}
