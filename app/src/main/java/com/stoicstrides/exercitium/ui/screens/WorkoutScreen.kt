package com.stoicstrides.exercitium.ui.screens

import com.stoicstrides.exercitium.ui.theme.screenBackground
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.stoicstrides.exercitium.data.db.ExerciseStatus
import com.stoicstrides.exercitium.data.db.ExerciseType
import com.stoicstrides.exercitium.data.db.WorkoutExerciseRow
import com.stoicstrides.exercitium.data.db.WorkoutSet
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.domain.SetField
import com.stoicstrides.exercitium.domain.WorkoutLogic
import com.stoicstrides.exercitium.domain.fields
import com.stoicstrides.exercitium.domain.units.Units
import com.stoicstrides.exercitium.ui.GymViewModel
import com.stoicstrides.exercitium.R
import com.stoicstrides.exercitium.ui.LocalRequestNotifications
import com.stoicstrides.exercitium.ui.LocalSnacks
import androidx.compose.ui.res.painterResource
import com.stoicstrides.exercitium.ui.WorkoutState
import com.stoicstrides.exercitium.ui.WorkoutUi
import com.stoicstrides.exercitium.ui.WorkoutViewModel
import com.stoicstrides.exercitium.ui.components.ButtonKind
import com.stoicstrides.exercitium.ui.components.ConfirmDialog
import com.stoicstrides.exercitium.ui.components.DurationEntryDialog
import com.stoicstrides.exercitium.ui.components.ExButton
import com.stoicstrides.exercitium.ui.components.KeepScreenOn
import com.stoicstrides.exercitium.ui.components.MutedText
import com.stoicstrides.exercitium.ui.components.NumberEntryDialog
import com.stoicstrides.exercitium.ui.components.NumberStepper
import com.stoicstrides.exercitium.ui.components.TopBar
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.Haptics
import com.stoicstrides.exercitium.ui.theme.Motion
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

internal sealed interface WorkoutDialog {
    data class Swap(val workoutExerciseId: Long) : WorkoutDialog
    data object AddExercise : WorkoutDialog
    data class EditExercise(val exerciseId: Long) : WorkoutDialog
    data class Entry(val setId: Long, val field: SetField) : WorkoutDialog
    data object Finish : WorkoutDialog
    data object Delete : WorkoutDialog
    data object Timers : WorkoutDialog
}

@Composable
fun WorkoutScreen(
    workoutId: Long,
    settings: AppSettings,
    gymVm: GymViewModel,
    onClose: () -> Unit,
) {
    val vm: WorkoutViewModel = viewModel(key = "workout-$workoutId", factory = WorkoutViewModel.factory(workoutId))
    val state by vm.state.collectAsStateWithLifecycle()
    val selectedId by vm.selectedSetId.collectAsStateWithLifecycle()
    val lastTime by vm.lastTime.collectAsStateWithLifecycle()
    val exercises by gymVm.exercises.collectAsStateWithLifecycle()

    when (val st = state) {
        WorkoutState.Loading -> Box(Modifier.fillMaxSize().screenBackground())
        WorkoutState.Gone -> LaunchedEffect(Unit) { onClose() }
        is WorkoutState.Ready -> {
            // Active workouts open in the focused flow; Overview shows every exercise and set.
            var overview by rememberSaveable { mutableStateOf(false) }
            BackHandler(enabled = overview && st.ui.active) { overview = false }
            if (st.ui.active && !overview) {
                FocusWorkout(
                    ui = st.ui,
                    vm = vm,
                    gymVm = gymVm,
                    settings = settings,
                    allExercises = exercises,
                    onClose = onClose,
                    onOverview = { overview = true },
                )
            } else {
                WorkoutContent(
                    ui = st.ui,
                    vm = vm,
                    gymVm = gymVm,
                    settings = settings,
                    selectedId = selectedId,
                    lastTime = lastTime,
                    allExercises = exercises,
                    onClose = if (st.ui.active) ({ overview = false }) else onClose,
                )
            }
        }
    }
}

@Composable
private fun WorkoutContent(
    ui: WorkoutUi,
    vm: WorkoutViewModel,
    gymVm: GymViewModel,
    settings: AppSettings,
    selectedId: Long?,
    lastTime: Map<Long, List<WorkoutSet>>,
    allExercises: List<com.stoicstrides.exercitium.data.db.Exercise>,
    onClose: () -> Unit,
) {
    val c = Ex.colors
    val snacks = LocalSnacks.current
    var dialog by remember { mutableStateOf<WorkoutDialog?>(null) }
    var menuOpen by remember { mutableStateOf(false) }

    if (ui.active) KeepScreenOn()
    val requestNotifications = LocalRequestNotifications.current
    LaunchedEffect(ui.active) { if (ui.active) requestNotifications() }

    val deleteSet: (Long) -> Unit = { setId ->
        vm.deleteSet(setId) { deleted ->
            snacks.show("Set deleted", "Undo") { vm.restoreSet(deleted) }
        }
    }

    Column(Modifier.fillMaxSize().screenBackground()) {
        TopBar(
            title = ui.workout.routineName ?: "Workout",
            subtitle = workoutSubtitle(ui),
            onBack = onClose,
            actions = {
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Workout options", tint = c.text)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (ui.active) {
                            DropdownMenuItem(text = { Text("Finish workout") }, onClick = {
                                menuOpen = false
                                dialog = WorkoutDialog.Finish
                            })
                        }
                        DropdownMenuItem(
                            text = { Text(if (ui.active) "Discard workout" else "Delete workout", color = c.danger) },
                            onClick = {
                                menuOpen = false
                                dialog = WorkoutDialog.Delete
                            },
                        )
                    }
                }
            },
        )

        if (ui.active) {
            val (done, total) = WorkoutLogic.exercisesDone(ui.exercises.map { it.entry }, ui.sets)
            ProgressLine(done, total)
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(ui.exercises, key = { it.entry.id }) { row ->
                ExerciseBlock(
                    row = row,
                    sets = ui.setsFor(row.entry.id),
                    selectedId = selectedId,
                    lastTime = lastTime[row.entry.exerciseId].orEmpty(),
                    settings = settings,
                    onSelect = vm::select,
                    onToggle = { set -> if (set.isDone) vm.untick(set.id) else vm.tick(set.id, settings) },
                    onDeleteSet = deleteSet,
                    onAddSet = { vm.addSet(row.entry.id, settings.gymWeightUnit) },
                    onSwap = { dialog = WorkoutDialog.Swap(row.entry.id) },
                    onSkip = { skipped -> vm.setSkipped(row.entry.id, skipped) },
                    onEditExercise = { dialog = WorkoutDialog.EditExercise(row.entry.exerciseId) },
                    onRemove = { vm.removeExercise(row.entry.id) },
                )
            }
            item(key = "footer") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (ui.exercises.isEmpty()) MutedText("No exercises yet. Add one to begin.")
                    ExButton(
                        "Add exercise",
                        onClick = { dialog = WorkoutDialog.AddExercise },
                        kind = ButtonKind.Secondary,
                        icon = Icons.Filled.Add,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        TimerBar(timers = vm.timers, onFinishStopwatch = vm::finishStopwatch)

        EditorPanel(
            ui = ui,
            selectedId = selectedId,
            settings = settings,
            vm = vm,
            onType = { setId, field -> dialog = WorkoutDialog.Entry(setId, field) },
            onDelete = deleteSet,
            onFinish = { dialog = WorkoutDialog.Finish },
            onTimers = { dialog = WorkoutDialog.Timers },
        )
    }

    WorkoutDialogHost(dialog, { dialog = it }, ui, vm, gymVm, settings, allExercises, onClose)
}

@Composable
internal fun WorkoutDialogHost(
    dialog: WorkoutDialog?,
    setDialog: (WorkoutDialog?) -> Unit,
    ui: WorkoutUi,
    vm: WorkoutViewModel,
    gymVm: GymViewModel,
    settings: AppSettings,
    allExercises: List<com.stoicstrides.exercitium.data.db.Exercise>,
    onClose: () -> Unit,
) {
    val snacks = LocalSnacks.current
    val unit = settings.gymWeightUnit
    when (val d = dialog) {
        null -> Unit
        is WorkoutDialog.Swap -> ExercisePickerSheet(
            title = "Swap for",
            exercises = allExercises,
            excludeIds = ui.exercises.map { it.entry.exerciseId }.toSet(),
            onPick = { id ->
                setDialog(null)
                vm.swap(d.workoutExerciseId, id, unit)
            },
            onCreate = { e, done -> gymVm.saveExercise(e, done) },
            onDismiss = { setDialog(null) },
        )
        WorkoutDialog.AddExercise -> ExercisePickerSheet(
            title = "Add exercise",
            exercises = allExercises,
            onPick = { id ->
                setDialog(null)
                vm.addExercise(id, unit)
            },
            onCreate = { e, done -> gymVm.saveExercise(e, done) },
            onDismiss = { setDialog(null) },
        )
        is WorkoutDialog.EditExercise -> {
            val exercise by produceState<com.stoicstrides.exercitium.data.db.Exercise?>(null, d.exerciseId) {
                value = gymVm.exercise(d.exerciseId)
            }
            exercise?.let { e ->
                ExerciseEditDialog(
                    initial = e,
                    typeLocked = true,
                    onDismiss = { setDialog(null) },
                    onSave = { updated ->
                        setDialog(null)
                        gymVm.saveExercise(updated)
                    },
                )
            }
        }
        is WorkoutDialog.Entry -> {
            val set = ui.sets.firstOrNull { it.id == d.setId }
            if (set == null) {
                setDialog(null)
            } else {
                ValueEntry(
                    set = set,
                    field = d.field,
                    settings = settings,
                    onDismiss = { setDialog(null) },
                    onValue = { v ->
                        setDialog(null)
                        vm.setValue(set.id, d.field, v)
                    },
                )
            }
        }
        WorkoutDialog.Finish -> {
            val ticked = ui.sets.count { it.isDone }
            val unticked = ui.sets.size - ticked
            if (ticked == 0) {
                ConfirmDialog(
                    title = "Nothing ticked yet",
                    text = "Discard this workout instead? Nothing will be saved.",
                    confirmLabel = "Discard",
                    dismissLabel = "Keep going",
                    danger = true,
                    onConfirm = {
                        setDialog(null)
                        vm.delete(onClose)
                    },
                    onDismiss = { setDialog(null) },
                )
            } else {
                ConfirmDialog(
                    title = "Finish workout?",
                    text = if (unticked > 0) {
                        "$unticked unticked ${if (unticked == 1) "set" else "sets"} will be left out."
                    } else {
                        "Every set is ticked. Nice."
                    },
                    confirmLabel = "Finish",
                    dismissLabel = "Keep going",
                    onConfirm = {
                        setDialog(null)
                        vm.finish {
                            snacks.show("Workout saved")
                            onClose()
                        }
                    },
                    onDismiss = { setDialog(null) },
                )
            }
        }
        WorkoutDialog.Timers -> TimersSheet(
            settings = settings,
            onChange = gymVm::updateSettings,
            timers = vm.timers,
            workoutId = ui.workout.id,
            onDismiss = { setDialog(null) },
        )
        WorkoutDialog.Delete -> ConfirmDialog(
            title = if (ui.active) "Discard this workout?" else "Delete this workout?",
            text = "Its sets will be deleted. This can't be undone.",
            confirmLabel = if (ui.active) "Discard" else "Delete",
            danger = true,
            onConfirm = {
                setDialog(null)
                vm.delete(onClose)
            },
            onDismiss = { setDialog(null) },
        )
    }
}


@Composable
internal fun workoutSubtitle(ui: WorkoutUi): String {
    val zone = ZoneId.systemDefault()
    val start = Instant.ofEpochMilli(ui.workout.startedAt).atZone(zone)
    if (!ui.active) {
        return LocalDate.ofEpochDay(ui.workout.epochDay).format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.UK))
    }
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(15_000)
            value = System.currentTimeMillis()
        }
    }
    val minutes = ((now - ui.workout.startedAt) / 60_000).coerceAtLeast(0)
    return "Started ${start.format(DateTimeFormatter.ofPattern("HH:mm", Locale.UK))} · $minutes min"
}

@Composable
private fun ProgressLine(done: Int, total: Int) {
    val c = Ex.colors
    val fraction by animateFloatAsState(
        targetValue = if (total == 0) 0f else done.toFloat() / total,
        animationSpec = tween(Motion.SLOW),
        label = "progress",
    )
    Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
        MutedText("$done of $total exercises done")
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(Ex.shapes.pill)
                .background(c.accentSoft),
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction)
                    .clip(Ex.shapes.pill)
                    .background(c.accent),
            )
        }
    }
}

@Composable
private fun ExerciseBlock(
    row: WorkoutExerciseRow,
    sets: List<WorkoutSet>,
    selectedId: Long?,
    lastTime: List<WorkoutSet>,
    settings: AppSettings,
    onSelect: (Long) -> Unit,
    onToggle: (WorkoutSet) -> Unit,
    onDeleteSet: (Long) -> Unit,
    onAddSet: () -> Unit,
    onSwap: () -> Unit,
    onSkip: (Boolean) -> Unit,
    onEditExercise: () -> Unit,
    onRemove: () -> Unit,
) {
    val c = Ex.colors
    val skipped = row.entry.status == ExerciseStatus.SKIPPED
    val anyDone = sets.any { it.isDone }
    var menuOpen by remember { mutableStateOf(false) }
    val shape = Ex.shapes.card

    Column(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (skipped) 0.55f else 1f }
            .clip(shape)
            .background(c.surface)
            .border(Ex.shapes.cardBorder, c.outline, shape)
            .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(row.exerciseName, style = Ex.type.title, color = c.text)
                if (skipped) MutedText("Skipped")
                row.exerciseNotes?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = Ex.type.bodySmall.copy(fontStyle = FontStyle.Italic), color = c.textMuted)
                }
                if (lastTime.isNotEmpty() && !skipped) {
                    MutedText(
                        "Last time: " + lastTime.take(4).joinToString(", ") {
                            WorkoutLogic.summary(row.exerciseType, it, settings.gymWeightUnit, settings.distanceUnit)
                        },
                    )
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Options for ${row.exerciseName}", tint = c.textMuted)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Add set") }, onClick = { menuOpen = false; onAddSet() })
                    if (!anyDone) {
                        DropdownMenuItem(text = { Text("Swap exercise") }, onClick = { menuOpen = false; onSwap() })
                    }
                    DropdownMenuItem(
                        text = { Text(if (skipped) "Unskip" else "Skip") },
                        onClick = { menuOpen = false; onSkip(!skipped) },
                    )
                    DropdownMenuItem(text = { Text("Edit name or note") }, onClick = { menuOpen = false; onEditExercise() })
                    if (!anyDone) {
                        DropdownMenuItem(
                            text = { Text("Remove from workout", color = c.danger) },
                            onClick = { menuOpen = false; onRemove() },
                        )
                    }
                }
            }
        }

        if (skipped) {
            ExButton("Unskip", onClick = { onSkip(false) }, kind = ButtonKind.Quiet)
        } else {
            Column(Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                sets.forEachIndexed { index, set ->
                    androidx.compose.runtime.key(set.id) {
                        SwipeableSetRow(
                            number = index + 1,
                            set = set,
                            type = row.exerciseType,
                            settings = settings,
                            selected = set.id == selectedId,
                            onSelect = { onSelect(set.id) },
                            onToggle = { onToggle(set) },
                            onDelete = { onDeleteSet(set.id) },
                        )
                    }
                }
                ExButton("Add set", onClick = onAddSet, kind = ButtonKind.Quiet, icon = Icons.Filled.Add)
            }
        }
    }
}

@Composable
private fun SwipeableSetRow(
    number: Int,
    set: WorkoutSet,
    type: ExerciseType,
    settings: AppSettings,
    selected: Boolean,
    onSelect: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    val c = Ex.colors
    val dismiss = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value != SwipeToDismissBoxValue.Settled) {
                onDelete()
                true
            } else {
                false
            }
        },
    )
    SwipeToDismissBox(
        state = dismiss,
        backgroundContent = {
            Row(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.danger)
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Delete, contentDescription = null, tint = c.background)
                Spacer(Modifier.weight(1f))
                Icon(Icons.Filled.Delete, contentDescription = null, tint = c.background)
            }
        },
    ) {
        SetRow(number, set, type, settings, selected, onSelect, onToggle, onDelete)
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun SetRow(
    number: Int,
    set: WorkoutSet,
    type: ExerciseType,
    settings: AppSettings,
    selected: Boolean,
    onSelect: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    val c = Ex.colors
    var menuOpen by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(shape)
                .background(if (set.isDone) c.accentSoft else c.surfaceRaised)
                .border(if (selected) 2.dp else 1.dp, if (selected) c.accent else c.outline, shape)
                .combinedClickable(
                    onClick = onSelect,
                    onLongClick = { menuOpen = true },
                    onLongClickLabel = "Set options",
                )
                .padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("$number", style = Ex.type.label, color = c.textMuted, modifier = Modifier.width(24.dp))
            Text(
                WorkoutLogic.summary(type, set, settings.gymWeightUnit, settings.distanceUnit),
                style = Ex.type.body,
                color = c.text,
                modifier = Modifier.weight(1f),
            )
            TickCircle(done = set.isDone, onToggle = onToggle)
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(text = { Text(if (set.isDone) "Untick" else "Tick") }, onClick = { menuOpen = false; onToggle() })
            DropdownMenuItem(text = { Text("Delete set", color = c.danger) }, onClick = { menuOpen = false; onDelete() })
        }
    }
}

/** The tick: pops with a spring and a firm buzz when ticked. */
@Composable
private fun TickCircle(done: Boolean, onToggle: () -> Unit) {
    val c = Ex.colors
    val view = LocalView.current
    val reduced = Ex.reducedMotion
    val pop = remember { Animatable(1f) }
    var lastDone by remember { mutableStateOf(done) }
    LaunchedEffect(done) {
        if (done && !lastDone && !reduced) {
            pop.snapTo(0.6f)
            pop.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 500f))
        }
        lastDone = done
    }
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClickLabel = if (done) "Untick set" else "Tick set") {
                if (!done) Haptics.confirm(view) else Haptics.tick(view)
                onToggle()
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(32.dp)
                .graphicsLayer {
                    scaleX = pop.value
                    scaleY = pop.value
                }
                .clip(CircleShape)
                .background(if (done) c.accent else c.surface)
                .border(2.dp, if (done) c.accent else c.outline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (done) Icon(Icons.Filled.Check, contentDescription = null, tint = c.onAccent, modifier = Modifier.size(20.dp))
        }
    }
}

/** Fixed panel at the bottom, in thumb reach: steppers for the selected set and the big tick button. */
@Composable
private fun EditorPanel(
    ui: WorkoutUi,
    selectedId: Long?,
    settings: AppSettings,
    vm: WorkoutViewModel,
    onType: (Long, SetField) -> Unit,
    onDelete: (Long) -> Unit,
    onFinish: () -> Unit,
    onTimers: () -> Unit,
) {
    val c = Ex.colors
    val set = ui.sets.firstOrNull { it.id == selectedId }
    val row = set?.let { ui.rowForSet(it) }
    if (set == null && !ui.active) return

    Column(
        Modifier
            .fillMaxWidth()
            .background(c.surface),
    ) {
        HorizontalDivider(color = c.outline, thickness = Ex.shapes.cardBorder)
        AnimatedContent(
            targetState = set?.id,
            transitionSpec = { fadeIn(tween(Motion.QUICK)) togetherWith fadeOut(tween(Motion.QUICK)) },
            label = "editor",
        ) { id ->
            val current = ui.sets.firstOrNull { it.id == id }
            val currentRow = current?.let { ui.rowForSet(it) }
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (current == null || currentRow == null) {
                    if (ui.active) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MutedText(
                                if (ui.sets.isEmpty()) "Add an exercise to start." else "Every set is ticked.",
                                Modifier.weight(1f),
                            )
                            TimerButton(onTimers)
                        }
                        ExButton("Finish workout", onClick = onFinish, modifier = Modifier.fillMaxWidth())
                    }
                } else {
                    val number = ui.setsFor(currentRow.entry.id).indexOfFirst { it.id == current.id } + 1
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(currentRow.exerciseName, style = Ex.type.label, color = c.text)
                            MutedText("Set $number")
                        }
                        TimerButton(onTimers)
                        IconButton(onClick = { onDelete(current.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete set", tint = c.textMuted)
                        }
                    }
                    currentRow.exerciseType.fields().forEach { field ->
                        FieldStepper(current, field, settings, vm, onType)
                    }
                    when {
                        !current.isDone -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            when (currentRow.exerciseType) {
                                ExerciseType.TIME -> ExButton(
                                    "Start ${Units.formatDuration(current.durationSec ?: 0)}",
                                    onClick = { vm.startSetTimer(current) },
                                    kind = ButtonKind.Secondary,
                                    enabled = (current.durationSec ?: 0) > 0,
                                    modifier = Modifier.weight(1f),
                                )
                                ExerciseType.DISTANCE_TIME -> ExButton(
                                    "Stopwatch",
                                    onClick = { vm.timers.startStopwatch(current.id, ui.workout.id) },
                                    kind = ButtonKind.Secondary,
                                    modifier = Modifier.weight(1f),
                                )
                                else -> Unit
                            }
                            ExButton(
                                "Tick set",
                                onClick = { vm.tick(current.id, settings) },
                                icon = Icons.Filled.Check,
                                haptic = Haptics::confirm,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        ui.active -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ExButton("Untick", onClick = { vm.untick(current.id) }, kind = ButtonKind.Secondary, modifier = Modifier.weight(1f))
                            ExButton("Next set", onClick = { vm.select(null) }, modifier = Modifier.weight(1f))
                        }
                        else -> ExButton("Done", onClick = { vm.select(null) }, kind = ButtonKind.Secondary, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
internal fun FieldStepper(
    set: WorkoutSet,
    field: SetField,
    settings: AppSettings,
    vm: WorkoutViewModel,
    onType: (Long, SetField) -> Unit,
) {
    val gym = settings.gymWeightUnit
    val dist = settings.distanceUnit
    val (value, text, unit, label) = when (field) {
        SetField.WEIGHT -> Quad(Units.gymValue(set.weightKg ?: 0.0, gym), Units.formatGymNumber(set.weightKg ?: 0.0, gym), Units.gymSymbol(gym), "Weight")
        SetField.REPS -> Quad((set.reps ?: 0).toDouble(), (set.reps ?: 0).toString(), "reps", "Reps")
        SetField.DURATION -> Quad((set.durationSec ?: 0).toDouble(), Units.formatDuration(set.durationSec ?: 0), "min:sec", "Time")
        SetField.DISTANCE -> Quad(Units.distanceValue(set.distanceM ?: 0.0, dist), Units.formatDistanceNumber(set.distanceM ?: 0.0, dist), Units.distanceSymbol(dist), "Distance")
    }
    NumberStepper(
        value = value,
        text = text,
        unit = unit,
        label = label,
        onStep = { steps -> vm.step(set, field, steps, gym, dist) },
        onTapValue = { onType(set.id, field) },
    )
}

@Composable
private fun TimerButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            painterResource(R.drawable.ic_stat_timer),
            contentDescription = "Timers",
            tint = Ex.colors.accent,
        )
    }
}

private data class Quad(val value: Double, val text: String, val unit: String, val label: String)

@Composable
internal fun ValueEntry(
    set: WorkoutSet,
    field: SetField,
    settings: AppSettings,
    onDismiss: () -> Unit,
    onValue: (Double) -> Unit,
) {
    val gym = settings.gymWeightUnit
    val dist = settings.distanceUnit
    when (field) {
        SetField.WEIGHT -> NumberEntryDialog(
            title = "Weight",
            initial = Units.formatGymNumber(set.weightKg ?: 0.0, gym),
            suffix = Units.gymSymbol(gym),
            onDismiss = onDismiss,
            onConfirm = { onValue(Units.gymValueToKg(it, gym)) },
        )
        SetField.REPS -> NumberEntryDialog(
            title = "Reps",
            initial = (set.reps ?: 0).toString(),
            suffix = "reps",
            wholeNumbersOnly = true,
            onDismiss = onDismiss,
            onConfirm = onValue,
        )
        SetField.DISTANCE -> NumberEntryDialog(
            title = "Distance",
            initial = Units.formatDistanceNumber(set.distanceM ?: 0.0, dist),
            suffix = Units.distanceSymbol(dist),
            onDismiss = onDismiss,
            onConfirm = { onValue(Units.distanceValueToMetres(it, dist)) },
        )
        SetField.DURATION -> DurationEntryDialog(
            title = "Time",
            initialSeconds = set.durationSec ?: 0,
            onDismiss = onDismiss,
            onConfirm = { onValue(it.toDouble()) },
        )
    }
}
