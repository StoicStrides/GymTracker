package com.stoicstrides.exercitium.ui.components

import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import com.stoicstrides.exercitium.ui.glass.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stoicstrides.exercitium.ui.theme.Ex

@Composable
fun TopBar(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Ex.colors.icon)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = Ex.type.title, color = Ex.colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) MutedText(subtitle)
        }
        actions()
    }
}

/** How long a workout page keeps the screen awake with nothing happening, and with a timer running. */
object ScreenAwake {
    var idleMs = 10 * 60_000L
    var timedMs = 60 * 60_000L
}

/**
 * Keeps the screen awake during a workout. Once nothing in [activity] has changed for a while, the
 * phone may sleep as usual, so a forgotten workout doesn't flatten the battery.
 */
@Composable
fun KeepScreenOn(timing: Boolean, activity: Any?) {
    val view = LocalView.current
    LaunchedEffect(view, timing, activity) {
        view.keepScreenOn = true
        delay(if (timing) ScreenAwake.timedMs else ScreenAwake.idleMs)
        view.keepScreenOn = false
    }
    DisposableEffect(view) {
        onDispose { view.keepScreenOn = false }
    }
}

/** A plain yes/no confirmation. [danger] colours the confirm button red. */
@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String = "Cancel",
    danger: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Ex.colors.surfaceRaised,
        title = { Text(title, style = Ex.type.title, color = Ex.colors.text) },
        text = { Text(text, style = Ex.type.body, color = Ex.colors.text) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmLabel, style = Ex.type.label, color = if (danger) Ex.colors.danger else Color.Unspecified)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismissLabel, style = Ex.type.label) } },
    )
}

/** Minutes and seconds, as two number-pad boxes. */
@Composable
fun DurationEntryDialog(
    title: String,
    initialSeconds: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val mText = (initialSeconds / 60).toString()
    val sText = (initialSeconds % 60).toString()
    var m by remember { mutableStateOf(TextFieldValue(mText, TextRange(0, mText.length))) }
    var s by remember { mutableStateOf(TextFieldValue(sText, TextRange(0, sText.length))) }
    val minutes = if (m.text.isBlank()) 0 else m.text.trim().toIntOrNull()?.takeIf { it >= 0 }
    val seconds = if (s.text.isBlank()) 0 else s.text.trim().toIntOrNull()?.takeIf { it in 0..59 }
    val total = if (minutes != null && seconds != null) minutes * 60 + seconds else null
    val submit = { if (total != null) onConfirm(total) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Ex.colors.surfaceRaised,
        title = { Text(title, style = Ex.type.title, color = Ex.colors.text) },
        text = {
            val focus = remember { FocusRequester() }
            val keyboard = LocalSoftwareKeyboardController.current
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = m,
                    onValueChange = { m = it },
                    singleLine = true,
                    suffix = { Text("min", style = Ex.type.body) },
                    textStyle = Ex.type.number.copy(fontSize = 28.sp, color = Ex.colors.text),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                    modifier = Modifier.weight(1f).focusRequester(focus),
                )
                OutlinedTextField(
                    value = s,
                    onValueChange = { s = it },
                    singleLine = true,
                    suffix = { Text("sec", style = Ex.type.body) },
                    textStyle = Ex.type.number.copy(fontSize = 28.sp, color = Ex.colors.text),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.weight(1f),
                )
            }
            LaunchedEffect(Unit) {
                focus.requestFocus()
                keyboard?.show()
            }
        },
        confirmButton = { TextButton(onClick = submit, enabled = total != null) { Text("Done", style = Ex.type.label) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", style = Ex.type.label) } },
    )
}
