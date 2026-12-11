package com.stoicstrides.exercitium.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.stoicstrides.exercitium.data.db.Exercise
import com.stoicstrides.exercitium.data.db.ExerciseType
import com.stoicstrides.exercitium.domain.label
import com.stoicstrides.exercitium.ui.components.ButtonKind
import com.stoicstrides.exercitium.ui.components.ExButton
import com.stoicstrides.exercitium.ui.components.MutedText
import com.stoicstrides.exercitium.ui.theme.Ex

/**
 * Create or edit an exercise. The type can't change once the exercise has history,
 * because its past sets were logged in that type.
 */
@Composable
fun ExerciseEditDialog(
    initial: Exercise?,
    hasHistory: Boolean,
    onDismiss: () -> Unit,
    onSave: (Exercise) -> Unit,
    onRemove: (() -> Unit)? = null,
    initialName: String = "",
) {
    val c = Ex.colors
    var name by remember { mutableStateOf(initial?.name ?: initialName) }
    var type by remember { mutableStateOf(initial?.type ?: ExerciseType.WEIGHT_REPS) }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var lowerIsBetter by remember { mutableStateOf(initial?.lowerIsBetter ?: false) }
    var showNotes by remember { mutableStateOf(!initial?.notes.isNullOrBlank()) }
    var pace by remember { mutableStateOf(initial?.targetSecPerRep?.let { com.stoicstrides.exercitium.domain.units.Units.formatNumber(it, 1) } ?: "") }
    val paceValue = com.stoicstrides.exercitium.domain.units.Units.parseDecimal(pace)
    val paceValid = pace.isBlank() || (paceValue != null && paceValue > 0)
    var confirmRemove by remember { mutableStateOf(false) }
    val valid = name.isNotBlank() && paceValid

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceRaised,
        title = { Text(if (initial == null) "New exercise" else "Edit exercise", style = Ex.type.title, color = c.text) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    textStyle = Ex.type.body.copy(color = c.text),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Type", style = Ex.type.label, color = c.textMuted)
                ExerciseType.entries.forEach { t ->
                    val selected = t == type
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .selectable(selected = selected, role = Role.RadioButton) { type = t }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .border(2.dp, if (selected) c.accent else c.outline, CircleShape)
                                .padding(4.dp)
                                .clip(CircleShape)
                                .background(if (selected) c.accent else c.surfaceRaised),
                        )
                        Spacer(Modifier.size(12.dp))
                        Text(
                            t.label(),
                            style = Ex.type.body,
                            color = c.text,
                        )
                    }
                }
                if (hasHistory && initial != null && type != initial.type) {
                    Text(
                        "Past sets keep what they recorded. Unticked sets in a workout in progress switch to the new type.",
                        style = Ex.type.bodySmall,
                        color = c.danger,
                    )
                }
                if (type == ExerciseType.WEIGHT_REPS) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Less weight is progress", style = Ex.type.body, color = c.text)
                            MutedText("For assisted machines, such as dip or pull-up assist.")
                        }
                        androidx.compose.material3.Switch(checked = lowerIsBetter, onCheckedChange = { lowerIsBetter = it })
                    }
                }
                if (type == ExerciseType.WEIGHT_REPS || type == ExerciseType.REPS) {
                    OutlinedTextField(
                        value = pace,
                        onValueChange = { pace = it },
                        label = { Text("Target pace, seconds per rep (optional)") },
                        supportingText = { Text("A set faster than this gets a warning.") },
                        isError = !paceValid,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                        textStyle = Ex.type.body.copy(color = c.text),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (showNotes) {
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes, such as seat height") },
                        textStyle = Ex.type.body.copy(color = c.text),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp),
                    )
                } else {
                    ExButton("Add a note", onClick = { showNotes = true }, kind = ButtonKind.Quiet)
                }
                if (onRemove != null) {
                    ExButton("Remove exercise", onClick = { confirmRemove = true }, kind = ButtonKind.Quiet)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    val base = initial ?: Exercise()
                    val keepsPace = type == ExerciseType.WEIGHT_REPS || type == ExerciseType.REPS
                    onSave(
                        base.copy(
                            name = name.trim(),
                            type = type,
                            notes = notes.trim().ifBlank { null },
                            targetSecPerRep = if (keepsPace && pace.isNotBlank()) paceValue else null,
                            lowerIsBetter = type == ExerciseType.WEIGHT_REPS && lowerIsBetter,
                        ),
                    )
                },
            ) { Text("Save", style = Ex.type.label) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", style = Ex.type.label) } },
    )

    if (confirmRemove && onRemove != null) {
        com.stoicstrides.exercitium.ui.components.ConfirmDialog(
            title = "Remove ${initial?.name ?: "exercise"}?",
            text = "It disappears from your exercise list and routines. Past workouts keep it.",
            confirmLabel = "Remove",
            danger = true,
            onConfirm = {
                confirmRemove = false
                onRemove()
            },
            onDismiss = { confirmRemove = false },
        )
    }
}

/** Bottom sheet to pick an exercise, with search and "New exercise". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisePickerSheet(
    title: String,
    exercises: List<Exercise>,
    onPick: (Long) -> Unit,
    onCreate: (Exercise, (Long) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    excludeIds: Set<Long> = emptySet(),
) {
    val c = Ex.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    val shown = exercises.filter { it.id !in excludeIds && it.name.contains(query.trim(), ignoreCase = true) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = c.surface) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = Ex.type.title, color = c.text)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text("Search") },
                singleLine = true,
                textStyle = Ex.type.body.copy(color = c.text),
                modifier = Modifier.fillMaxWidth(),
            )
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                items(shown, key = { it.id }) { e ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onPick(e.id) }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                    ) {
                        Text(e.name, style = Ex.type.body, color = c.text)
                        MutedText(e.type.label())
                    }
                }
                if (shown.isEmpty()) {
                    item { MutedText(if (exercises.isEmpty()) "No exercises yet." else "No matches.", Modifier.padding(8.dp)) }
                }
            }
            ExButton(
                "New exercise",
                onClick = { creating = true },
                icon = Icons.Filled.Add,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
        }
    }

    if (creating) {
        ExerciseEditDialog(
            initial = null,
            initialName = query.trim(),
            hasHistory = false,
            onDismiss = { creating = false },
            onSave = { e ->
                creating = false
                onCreate(e) { id -> onPick(id) }
            },
        )
    }
}
