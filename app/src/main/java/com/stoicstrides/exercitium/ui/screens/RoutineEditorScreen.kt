package com.stoicstrides.exercitium.ui.screens

import com.stoicstrides.exercitium.ui.glass.Pane
import com.stoicstrides.exercitium.ui.glass.plate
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
import androidx.compose.foundation.layout.size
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
import com.stoicstrides.exercitium.ui.glass.AlertDialog
import com.stoicstrides.exercitium.ui.glass.DropdownMenu
import com.stoicstrides.exercitium.ui.components.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Icon
import com.stoicstrides.exercitium.ui.components.IconButton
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
    val histories by vm.histories.collectAsStateWithLifecycle()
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
            if (items.isNotEmpty()) {
                item(key = "progress") { RoutineProgressCard(items, histories, settings) }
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
        Column(Modifier.fillMaxWidth().plate(androidx.compose.ui.graphics.RectangleShape, c.surface, Pane.CARD)) {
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
                    onValueChange = { text = it.take(200) },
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
            .plate(shape, c.surface, Pane.CARD, c.outline, Ex.shapes.cardBorder)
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

private val LINE_COLOURS = listOf(
    androidx.compose.ui.graphics.Color(0xFF8E5CFF), androidx.compose.ui.graphics.Color(0xFFE5484D),
    androidx.compose.ui.graphics.Color(0xFF3D8BFD), androidx.compose.ui.graphics.Color(0xFFF2C230),
    androidx.compose.ui.graphics.Color(0xFF2EB67D), androidx.compose.ui.graphics.Color(0xFFFF8A3D),
    androidx.compose.ui.graphics.Color(0xFFE85AAD), androidx.compose.ui.graphics.Color(0xFF2CC5D2),
)

/**
 * Every exercise in the routine on one graph. "% progress" puts all types on one scale (change
 * from each exercise's first session in its main record); "kg" shows heaviest weight for weight exercises.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun RoutineProgressCard(
    items: List<RoutineItem>,
    histories: Map<Long, List<com.stoicstrides.exercitium.data.db.ExerciseSetRow>>,
    settings: AppSettings,
) {
    val c = Ex.colors
    var percent by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
    val series = remember(items, histories, percent, settings.gymWeightUnit) {
        items.mapIndexedNotNull { i, item ->
            val rows = histories[item.entry.exerciseId].orEmpty()
            val colour = LINE_COLOURS[i % LINE_COLOURS.size]
            if (percent) {
                val metric = com.stoicstrides.exercitium.domain.Stats.primaryMetric(item.exerciseType)
                com.stoicstrides.exercitium.ui.components.ChartSeries(
                    label = item.exerciseName,
                    color = colour,
                    points = com.stoicstrides.exercitium.domain.Stats.progressPercent(
                        com.stoicstrides.exercitium.domain.Stats.series(rows, metric, item.exerciseInverted), metric, item.exerciseInverted,
                    ),
                    rightAxis = false,
                    format = { v -> (if (v >= 0) "+" else "") + com.stoicstrides.exercitium.domain.units.Units.formatNumber(v, 0) + "%" },
                )
            } else if (item.exerciseType == com.stoicstrides.exercitium.data.db.ExerciseType.WEIGHT_REPS) {
                com.stoicstrides.exercitium.ui.components.ChartSeries(
                    label = item.exerciseName,
                    color = colour,
                    points = com.stoicstrides.exercitium.domain.Stats.series(rows, com.stoicstrides.exercitium.domain.Metric.HEAVIEST, item.exerciseInverted),
                    rightAxis = false,
                    format = { v -> com.stoicstrides.exercitium.domain.units.Units.formatGymWeight(v, settings.gymWeightUnit) },
                )
            } else {
                null
            }
        }
    }
    com.stoicstrides.exercitium.ui.components.ExCard(title = "Progress") {
        com.stoicstrides.exercitium.ui.components.SegmentedChoice(
            options = listOf(true, false),
            current = percent,
            label = { if (it) "% progress" else "kg" },
            onSelect = { percent = it },
        )
        com.stoicstrides.exercitium.ui.components.MultiLineChart(series = series, rightPad = 14.dp)
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            series.filter { it.points.isNotEmpty() }.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.layout.Box(
                        Modifier.size(12.dp).clip(androidx.compose.foundation.shape.CircleShape).background(s.color),
                    )
                    Text(" ${s.label}", style = Ex.type.bodySmall, color = c.text)
                }
            }
        }
        MutedText(
            if (percent) "Change in each exercise's main record since its first session: heaviest weight (lightest for assisted ones), most reps, longest time or pace."
            else "Heaviest weight each session, for weight exercises.",
        )
    }
}
