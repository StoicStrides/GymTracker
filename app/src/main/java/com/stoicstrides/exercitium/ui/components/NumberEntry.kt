package com.stoicstrides.exercitium.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import com.stoicstrides.exercitium.ui.glass.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stoicstrides.exercitium.domain.units.Units
import com.stoicstrides.exercitium.ui.theme.Ex

/** Number pad entry. The current value starts selected, so typing replaces it. */
@Composable
fun NumberEntryDialog(
    title: String,
    initial: String,
    suffix: String,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit,
    wholeNumbersOnly: Boolean = false,
) {
    var field by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val parsed = Units.parseDecimal(field.text)?.takeIf { !wholeNumbersOnly || it % 1.0 == 0.0 }
    val submit = { parsed?.let(onConfirm); Unit }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Ex.colors.surfaceRaised,
        title = { Text(title, style = Ex.type.title, color = Ex.colors.text) },
        text = {
            val focus = remember { FocusRequester() }
            val keyboard = LocalSoftwareKeyboardController.current
            OutlinedTextField(
                value = field,
                onValueChange = { field = it },
                singleLine = true,
                suffix = { Text(suffix, style = Ex.type.body) },
                textStyle = Ex.type.number.copy(fontSize = 30.sp, color = Ex.colors.text),
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (wholeNumbersOnly) KeyboardType.Number else KeyboardType.Decimal,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.focusRequester(focus),
            )
            LaunchedEffect(Unit) {
                focus.requestFocus()
                keyboard?.show()
            }
        },
        confirmButton = {
            TextButton(onClick = submit, enabled = parsed != null) { Text("Done", style = Ex.type.label) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", style = Ex.type.label) }
        },
    )
}

/** Stone and pounds as two boxes, since a single number pad can't type "11 st 2.5 lb" easily. */
@Composable
fun StonePoundsEntryDialog(
    title: String,
    initialKg: Double,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit,
) {
    val start = remember { Units.kgToStonePounds(initialKg) }
    val stText = start.stone.toString()
    val lbText = Units.formatNumber(start.pounds, 1)
    var st by remember { mutableStateOf(TextFieldValue(stText, TextRange(0, stText.length))) }
    var lb by remember { mutableStateOf(TextFieldValue(lbText, TextRange(0, lbText.length))) }
    val stone = st.text.trim().toIntOrNull()?.takeIf { it >= 0 }
    val pounds = (if (lb.text.isBlank()) 0.0 else Units.parseDecimal(lb.text))?.takeIf { it < 14 }
    val valid = stone != null && pounds != null
    val submit = {
        if (stone != null && pounds != null) onConfirm(Units.stonePoundsToKg(stone, pounds))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Ex.colors.surfaceRaised,
        title = { Text(title, style = Ex.type.title, color = Ex.colors.text) },
        text = {
            val focus = remember { FocusRequester() }
            val keyboard = LocalSoftwareKeyboardController.current
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = st,
                    onValueChange = { st = it },
                    singleLine = true,
                    suffix = { Text("st", style = Ex.type.body) },
                    textStyle = Ex.type.number.copy(fontSize = 28.sp, color = Ex.colors.text),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                    modifier = Modifier.weight(1f).focusRequester(focus),
                )
                OutlinedTextField(
                    value = lb,
                    onValueChange = { lb = it },
                    singleLine = true,
                    suffix = { Text("lb", style = Ex.type.body) },
                    textStyle = Ex.type.number.copy(fontSize = 28.sp, color = Ex.colors.text),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.weight(1f),
                )
            }
            LaunchedEffect(Unit) {
                focus.requestFocus()
                keyboard?.show()
            }
        },
        confirmButton = {
            TextButton(onClick = submit, enabled = valid) { Text("Done", style = Ex.type.label) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", style = Ex.type.label) }
        },
    )
}
