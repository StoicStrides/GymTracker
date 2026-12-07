package com.stoicstrides.exercitium.ui.screens

import com.stoicstrides.exercitium.ui.theme.screenBackground
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.stoicstrides.exercitium.data.db.RoutineItem
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.domain.label
import com.stoicstrides.exercitium.ui.GymViewModel
import com.stoicstrides.exercitium.ui.RoutineEditorViewModel
import com.stoicstrides.exercitium.ui.components.ButtonKind
import com.stoicstrides.exercitium.ui.components.ConfirmDialog
import com.stoicstrides.exercitium.ui.components.ExButton
import com.stoicstrides.exercitium.ui.components.MutedText
import com.stoicstrides.exercitium.ui.components.TopBar
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.Haptics

@Composable
fun RoutineEditorScreen(
    routineId: Long,
    settings: AppSettings,
    gymVm: GymViewModel,
    onClose: () -> Unit,
    onOpenWorkout: (Long) -> Unit,
) {
    val vm: RoutineEditorViewModel = viewModel(key = "routine-$routineId", factory = RoutineEditorViewModel.factory(routineId))
    val routine by vm.routine.collectAsStateWithLifecycle()
    val items by vm.items.collectAsStateWithLifecycle()
    val exercises by gymVm.exercises.collectAsStateWithLifecycle()
    val active by gymVm.activeWorkout.collectAsStateWithLifecycle()
    val c = Ex.colors

    var name by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(routine?.id) {
        if (name == null && routine != null) name = routine?.name
    }
    var picking by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().screenBackground()) {
        TopBar(
            title = "Routine",
            onBack = onClose,
            actions = {
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Routine options", tint = c.icon)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("Rename") }, onClick = {
                            menuOpen = false
                            renaming = true
                        })
                        DropdownMenuItem(text = { Text("Delete routine", color = c.danger) }, onClick = {
                            menuOpen = false
                            confirmDelete = true
                        })
                    }
                }
            },
        )
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "name") {
                Text(routine?.name ?: "", style = Ex.type.display.copy(fontSize = 30.sp, lineHeight = 36.sp), color = c.text)
            }
            if (items.isEmpty()) {
                item(key = "empty") { MutedText("No exercises yet. Add the ones this routine uses.") }
            }
            itemsIndexed(items, key = { _, it -> it.entry.id }) { index, item ->
                RoutineItemRow(
                    item = item,
                    isFirst = index == 0,
                    isLast = index == items.lastIndex,
                    onSets = { vm.setTargetSets(item.entry, it) },
                    onMove = { vm.move(item.entry, it) },
                    onRemove = { vm.remove(item.entry) },
                )
            }
            item(key = "add") {
                ExButton(
                    "Add exercise",
                    onClick = { picking = true },
                    kind = ButtonKind.Secondary,
                    icon = Icons.Filled.Add,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Column(Modifier.fillMaxWidth().background(c.surface)) {
            HorizontalDivider(color = c.outline, thickness = Ex.shapes.cardBorder)
            val activeWorkout = active
            ExButton(
                text = if (activeWorkout != null) "Resume workout in progress" else "Start workout",
                icon = Icons.Filled.PlayArrow,
                enabled = activeWorkout != null || items.isNotEmpty(),
                onClick = {
                    if (activeWorkout != null) onOpenWorkout(activeWorkout.id)
                    else gymVm.startWorkout(routineId, settings.gymWeightUnit, onOpenWorkout)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            )
        }
    }

    if (picking) {
        ExercisePickerSheet(
            title = "Add to routine",
            exercises = exercises,
            excludeIds = items.map { it.entry.exerciseId }.toSet(),
            onPick = { id ->
                picking = false
                vm.add(id)
            },
            onCreate = { e, done -> gymVm.saveExercise(e, done) },
            onDismiss = { picking = false },
        )
    }
    if (renaming) {
        var text by remember { mutableStateOf(routine?.name ?: "") }
        AlertDialog(
            onDismissRequest = { renaming = false },
            containerColor = c.surfaceRaised,
            title = { Text("Rename routine", style = Ex.type.title, color = c.text) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    textStyle = Ex.type.body.copy(color = c.text),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(enabled = text.isNotBlank(), onClick = {
                    vm.rename(text.trim())
                    renaming = false
                }) { Text("Save", style = Ex.type.label) }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel", style = Ex.type.label) } },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete ${routine?.name ?: "routine"}?",
            text = "Past workouts from this routine are kept.",
            confirmLabel = "Delete",
            danger = true,
            onConfirm = {
                confirmDelete = false
                vm.archive(onClose)
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun RoutineItemRow(
    item: RoutineItem,
    isFirst: Boolean,
    isLast: Boolean,
    onSets: (Int) -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
) {
    // Changes are behind ⋮ so nothing shifts by accident.
    val c = Ex.colors
    val shape = Ex.shapes.card
    var open by remember { mutableStateOf(false) }
    var editingSets by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surface)
            .border(Ex.shapes.cardBorder, c.outline, shape)
            .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(item.exerciseName, style = Ex.type.body, color = c.text)
            MutedText("${item.exerciseType.label()} \u00b7 ${item.entry.targetSets} ${if (item.entry.targetSets == 1) "set" else "sets"}")
        }
        Box {
            IconButton(onClick = { open = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = "Options for ${item.exerciseName}", tint = c.icon)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(text = { Text("Change sets") }, onClick = { open = false; editingSets = true })
                if (!isFirst) DropdownMenuItem(text = { Text("Move up") }, onClick = { open = false; onMove(-1) })
                if (!isLast) DropdownMenuItem(text = { Text("Move down") }, onClick = { open = false; onMove(1) })
                DropdownMenuItem(text = { Text("Remove", color = c.danger) }, onClick = { open = false; onRemove() })
            }
        }
    }
    if (editingSets) {
        com.stoicstrides.exercitium.ui.components.NumberEntryDialog(
            title = "Sets for ${item.exerciseName}",
            initial = item.entry.targetSets.toString(),
            suffix = "sets",
            wholeNumbersOnly = true,
            onDismiss = { editingSets = false },
            onConfirm = { v ->
                editingSets = false
                onSets(v.toInt().coerceIn(1, 20))
            },
        )
    }
}
