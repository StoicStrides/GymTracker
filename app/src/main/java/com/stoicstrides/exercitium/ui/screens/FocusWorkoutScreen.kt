package com.stoicstrides.exercitium.ui.screens

import com.stoicstrides.exercitium.ui.theme.screenBackground
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stoicstrides.exercitium.data.db.Exercise
import com.stoicstrides.exercitium.data.db.ExerciseStatus
import com.stoicstrides.exercitium.data.db.ExerciseType
import com.stoicstrides.exercitium.data.db.WorkoutExerciseRow
import com.stoicstrides.exercitium.data.db.WorkoutSet
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.domain.FocusStep
import com.stoicstrides.exercitium.domain.SetField
import com.stoicstrides.exercitium.domain.SetInfo
import com.stoicstrides.exercitium.domain.WorkoutLogic
import com.stoicstrides.exercitium.domain.units.Units
import com.stoicstrides.exercitium.timers.CountdownKind
import com.stoicstrides.exercitium.timers.TimerMath
import com.stoicstrides.exercitium.ui.GymViewModel
import com.stoicstrides.exercitium.ui.LocalRequestNotifications
import com.stoicstrides.exercitium.ui.LocalSnacks
import com.stoicstrides.exercitium.ui.WorkoutUi
import com.stoicstrides.exercitium.ui.WorkoutViewModel
import com.stoicstrides.exercitium.ui.components.ButtonKind
import com.stoicstrides.exercitium.ui.components.ExButton
import com.stoicstrides.exercitium.ui.components.ExCard
import com.stoicstrides.exercitium.ui.components.KeepScreenOn
import com.stoicstrides.exercitium.ui.components.MutedText
import com.stoicstrides.exercitium.ui.components.TopBar
import com.stoicstrides.exercitium.ui.components.rememberPressScale
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.Haptics
import com.stoicstrides.exercitium.ui.theme.Motion
import kotlin.math.ceil

/**
 * The focused workout: one box at a time.
 * Pick exercise → set (weight + big Start timer) → timer running → "How many reps?" → rest → next set.
 */
@Composable
fun FocusWorkout(
    ui: WorkoutUi,
    vm: WorkoutViewModel,
    gymVm: GymViewModel,
    settings: AppSettings,
    allExercises: List<Exercise>,
    onClose: () -> Unit,
    onOverview: () -> Unit,
) {
    val c = Ex.colors
    val step by vm.focus.collectAsStateWithLifecycle()
    val lastTime by vm.lastTime.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<WorkoutDialog?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    val reduced = Ex.reducedMotion
    val snacks = LocalSnacks.current

    KeepScreenOn()
    val requestNotifications = LocalRequestNotifications.current
    LaunchedEffect(Unit) { requestNotifications() }

    Column(Modifier.fillMaxSize().screenBackground()) {
        TopBar(
            title = ui.workout.routineName ?: "Workout",
            subtitle = workoutSubtitle(ui),
            onBack = onClose,
            actions = {
                IconButton(onClick = onOverview) {
                    Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Overview of all sets", tint = c.icon)
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Workout options", tint = c.icon)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("Finish workout") }, onClick = {
                            menuOpen = false
                            dialog = WorkoutDialog.Finish
                        })
                        DropdownMenuItem(text = { Text("Discard workout", color = c.danger) }, onClick = {
                            menuOpen = false
                            dialog = WorkoutDialog.Delete
                        })
                    }
                }
            },
        )

        val current = step
        if (current != null) {
            AnimatedContent(
                targetState = current,
                contentKey = { stepKey(it) },
                transitionSpec = {
                    if (reduced) {
                        fadeIn(tween(Motion.QUICK)) togetherWith fadeOut(tween(Motion.QUICK))
                    } else {
                        (slideInVertically(Motion.glide()) { h -> h / 8 } + fadeIn(tween(Motion.MEDIUM))) togetherWith
                            (slideOutVertically(Motion.glide()) { h -> -h / 10 } + fadeOut(tween(Motion.QUICK)))
                    }
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                label = "focusStep",
            ) { st ->
                val onMenu: (SetInfo, MenuAction) -> Unit = { info, action ->
                    when (action) {
                        MenuAction.ChooseAnother -> {
                            vm.cancelSetTiming(info)
                            vm.pickAnotherExercise()
                        }
                        MenuAction.Skip -> {
                            vm.cancelSetTiming(info)
                            dialog = WorkoutDialog.Skip(info.row.entry.id, thenPick = true)
                        }
                        MenuAction.Swap -> dialog = WorkoutDialog.Swap(info.row.entry.id)
                        MenuAction.Edit -> dialog = WorkoutDialog.EditExercise(info.row.entry.exerciseId)
                        MenuAction.DeleteSet -> {
                            vm.cancelSetTiming(info)
                            vm.deleteSet(info.set.id) { deleted -> snacks.show("Set deleted", "Undo") { vm.restoreSet(deleted) } }
                        }
                        MenuAction.DeletePrevious -> {
                            ui.setsFor(info.row.entry.id).lastOrNull { it.isDone }?.let { prev ->
                                vm.deleteSet(prev.id) { deleted -> snacks.show("Previous set deleted", "Undo") { vm.restoreSet(deleted) } }
                            }
                        }
                    }
                }
                when (st) {
                    is FocusStep.PickExercise -> PickExerciseStep(
                        settings = settings,
                        ui = ui,
                        firstPick = st.firstPick,
                        vm = vm,
                        onChoose = { vm.chooseExercise(it, settings.gymWeightUnit) },
                        onAdd = { dialog = WorkoutDialog.AddExercise },
                        onFinish = { dialog = WorkoutDialog.Finish },
                    )
                    is FocusStep.Ready -> SetStep(st.info, false, ui, vm, settings, lastTime, onMenu, gymVm::updateSettings) { dialog = it }
                    is FocusStep.Running -> SetStep(st.info, true, ui, vm, settings, lastTime, onMenu, gymVm::updateSettings) { dialog = it }
                    is FocusStep.Ask -> AskStep(st.info, vm, settings, onMenu) { dialog = it }
                    is FocusStep.Rest -> SetStep(st.next, false, ui, vm, settings, lastTime, onMenu, gymVm::updateSettings, resting = true) { dialog = it }
                }
            }
        }
    }

    WorkoutDialogHost(dialog, { dialog = it }, ui, vm, gymVm, settings, allExercises, onClose)
}

/** Ready and Running share a key, so the big timer stays put when it starts. */
private fun stepKey(step: FocusStep): String = when (step) {
    is FocusStep.PickExercise -> "pick"
    is FocusStep.Ready -> "set-${step.info.set.id}"
    is FocusStep.Running -> "set-${step.info.set.id}"
    is FocusStep.Ask -> "ask-${step.info.set.id}"
    is FocusStep.Rest -> "set-${step.next.set.id}"
}

private enum class MenuAction { ChooseAnother, Skip, Swap, Edit, DeleteSet, DeletePrevious }

// ---------------------------------------------------------------- Pick an exercise

@Composable
private fun PickExerciseStep(
    settings: AppSettings,
    ui: WorkoutUi,
    firstPick: Boolean,
    vm: WorkoutViewModel,
    onChoose: (Long) -> Unit,
    onAdd: () -> Unit,
    onFinish: () -> Unit,
) {
    val anyDone = ui.sets.any { it.isDone }
    val allDone = ui.sets.isNotEmpty() && ui.exercises
        .filter { it.entry.status == ExerciseStatus.ACTIVE }
        .all { row -> ui.setsFor(row.entry.id).let { s -> s.isNotEmpty() && s.all { it.isDone } } }
    Column(Modifier.fillMaxSize()) {
        TimerBar(timers = vm.timers, onFinishStopwatch = { vm.finishStopwatch(settings) })
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "q") {
                Text(
                    when {
                        firstPick -> "Which exercise first?"
                        allDone -> "All done. Anything else?"
                        else -> "What's next?"
                    },
                    style = Ex.type.display.copy(fontSize = 30.sp, lineHeight = 36.sp),
                    color = Ex.colors.text,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            items(ui.exercises, key = { it.entry.id }) { row ->
                ExerciseChoice(row, ui.setsFor(row.entry.id), onClick = { onChoose(row.entry.id) })
            }
            item(key = "add") {
                ExButton("Add exercise", onClick = onAdd, kind = ButtonKind.Quiet, icon = Icons.Filled.Add)
            }
        }
        if (anyDone) {
            ExButton(
                "Finish workout",
                onClick = onFinish,
                kind = if (allDone) ButtonKind.Primary else ButtonKind.Secondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun ExerciseChoice(row: WorkoutExerciseRow, sets: List<WorkoutSet>, onClick: () -> Unit) {
    val c = Ex.colors
    val view = LocalView.current
    val interaction = remember { MutableInteractionSource() }
    val scale by rememberPressScale(interaction, 0.97f)
    val done = sets.count { it.isDone }
    val complete = sets.isNotEmpty() && done == sets.size
    val skipped = row.entry.status == ExerciseStatus.SKIPPED
    val shape = Ex.shapes.card
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (complete) c.accentSoft else c.surface)
            .border(Ex.shapes.cardBorder, if (complete) c.accent else c.outline, shape)
            .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button) {
                Haptics.tick(view)
                onClick()
            }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(row.exerciseName, style = Ex.type.title, color = c.text)
            MutedText(
                when {
                    skipped -> "Skipped" + (row.entry.skipReason?.let { " ($it)" } ?: "") + " · tap to do it after all"
                    complete -> "$done of ${sets.size} sets · tap for one more"
                    else -> "$done of ${sets.size} sets"
                },
            )
        }
        if (complete) {
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(c.accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Check, contentDescription = "Done", tint = c.onAccent, modifier = Modifier.size(20.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- A set: weight box and the big timer

@Composable
private fun StepHeader(
    info: SetInfo,
    onMenu: (SetInfo, MenuAction) -> Unit,
    canSwap: Boolean,
    hasPrevious: Boolean,
    showCounter: Boolean = false,
) {
    val c = Ex.colors
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.Top) {
        // Same width as the menu button, so the name sits in the true centre.
        Spacer(Modifier.width(48.dp))
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                info.row.exerciseName,
                style = Ex.type.display.copy(fontSize = 30.sp, lineHeight = 36.sp),
                color = c.text,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            if (showCounter) MutedText("Set ${info.number} of ${info.of}")
            info.row.exerciseNotes?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it,
                    style = Ex.type.bodySmall.copy(fontStyle = FontStyle.Italic),
                    color = c.textMuted,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        Box {
            IconButton(onClick = { open = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = "Exercise options", tint = c.icon)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(text = { Text("Choose another exercise") }, onClick = { open = false; onMenu(info, MenuAction.ChooseAnother) })
                DropdownMenuItem(text = { Text("Skip this exercise") }, onClick = { open = false; onMenu(info, MenuAction.Skip) })
                if (canSwap) {
                    DropdownMenuItem(text = { Text("Swap exercise") }, onClick = { open = false; onMenu(info, MenuAction.Swap) })
                }
                DropdownMenuItem(text = { Text("Edit name, note or pace") }, onClick = { open = false; onMenu(info, MenuAction.Edit) })
                if (hasPrevious) {
                    DropdownMenuItem(
                        text = { Text("Delete previous set", color = c.danger) },
                        onClick = { open = false; onMenu(info, MenuAction.DeletePrevious) },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Delete this set", color = c.danger) },
                    onClick = { open = false; onMenu(info, MenuAction.DeleteSet) },
                )
            }
        }
    }
}

@Composable
private fun SetStep(
    info: SetInfo,
    running: Boolean,
    ui: WorkoutUi,
    vm: WorkoutViewModel,
    settings: AppSettings,
    lastTime: Map<Long, List<WorkoutSet>>,
    onMenu: (SetInfo, MenuAction) -> Unit,
    onChangeSettings: ((AppSettings) -> AppSettings) -> Unit,
    resting: Boolean = false,
    onDialog: (WorkoutDialog) -> Unit,
) {
    val timerState by vm.timers.state.collectAsStateWithLifecycle()
    val records by vm.records.collectAsStateWithLifecycle()
    val view = LocalView.current
    val c = Ex.colors
    val type = info.row.exerciseType
    val canSwap = ui.setsFor(info.row.entry.id).none { it.isDone }
    val setLabel = "Set ${info.number} of ${info.of}"

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 8.dp)) {
        StepHeader(info, onMenu, canSwap, hasPrevious = ui.setsFor(info.row.entry.id).any { it.isDone })
        Spacer(Modifier.height(10.dp))

        // While resting, this is already the next set, so its weight can be set ready.
        val boxField = when (type) {
            ExerciseType.WEIGHT_REPS -> SetField.WEIGHT
            ExerciseType.TIME -> SetField.DURATION
            else -> null
        }
        if (boxField != null && !(running && type == ExerciseType.TIME)) {
            ExCard(title = if (boxField == SetField.WEIGHT) "What weight?" else "How long?") {
                FieldStepper(info.set, boxField, settings, vm) { id, f -> onDialog(WorkoutDialog.Entry(id, f)) }
            }
        } else if (type == ExerciseType.REPS && !running) {
            MutedText("Aim: ${info.set.reps ?: 0} reps")
        }

        // The big ring fills the lower half: rest, then START, then the set's own timer.
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val rest = timerState.countdown?.takeIf { it.kind == CountdownKind.REST }
            val sw = timerState.stopwatch?.takeIf { it.setId == info.set.id }
            val cd = timerState.countdown?.takeIf { it.kind == CountdownKind.SET && it.setId == info.set.id }
            val now = rememberNow(running = rest?.running == true || sw?.running == true || cd?.running == true)
            val countIn = TimerMath.countInLeft(sw?.startedAt ?: cd?.startsAt, now)
            LaunchedEffect(countIn) {
                if (countIn > 0) Haptics.tick(view) else if (running) Haptics.confirm(view)
            }
            when {
                resting && rest != null -> BigTimer(
                    topLabel = setLabel,
                    time = Units.formatDuration(ceil(TimerMath.remainingMs(rest, now) / 1000.0).toInt()),
                    label = if (rest.running) "REST" else "PAUSED",
                    fraction = TimerMath.fractionLeft(rest, now),
                    pulse = false,
                    onTap = { vm.startSet(info, settings) },
                    hint = "Tap to start now",
                )
                !running -> {
                    val isTime = type == ExerciseType.TIME
                    BigTimer(
                    topLabel = setLabel,
                        time = Units.formatDuration(if (isTime) info.set.durationSec ?: 0 else 0),
                        label = "START",
                        fraction = if (isTime) 1f else 0f,
                        pulse = true,
                        onTap = { vm.startSet(info, settings) },
                    )
                }
                countIn > 0 -> BigTimer(
                    topLabel = setLabel,
                    time = "$countIn",
                    label = "GET READY",
                    fraction = if (cd != null) 1f else 0f,
                    pulse = false,
                    onTap = { vm.cancelSetTiming(info) },
                    hint = "Tap to cancel",
                )
                sw != null -> {
                    val ms = TimerMath.elapsedMs(sw, now)
                    BigTimer(
                    topLabel = setLabel,
                        time = Units.formatDuration((ms / 1000).toInt()),
                        label = "STOP",
                        fraction = (ms % 60_000L) / 60_000f,
                        pulse = false,
                        onTap = { vm.stopSet(info, settings) },
                    )
                }
                cd != null -> BigTimer(
                    topLabel = setLabel,
                    time = Units.formatDuration(ceil(TimerMath.remainingMs(cd, now) / 1000.0).toInt()),
                    label = "STOP",
                    fraction = TimerMath.fractionLeft(cd, now),
                    pulse = false,
                    onTap = { vm.stopSet(info, settings) },
                )
            }
        }

        if (resting) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ExButton("\u221215 s", onClick = { vm.timers.addTime(-15) }, kind = ButtonKind.Secondary, modifier = Modifier.weight(1f))
                ExButton("+15 s", onClick = { vm.timers.addTime(15) }, kind = ButtonKind.Secondary, modifier = Modifier.weight(1f))
                ExButton("Skip", onClick = { vm.timers.stopCountdown() }, modifier = Modifier.weight(1f))
            }
        }
        if (running) {
            ExButton(
                "Cancel this set's timer",
                onClick = { vm.cancelSetTiming(info) },
                kind = ButtonKind.Secondary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (!running) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Go straight into the next set after rest", style = Ex.type.bodySmall, color = c.text, modifier = Modifier.weight(1f))
                androidx.compose.material3.Switch(
                    checked = settings.autoNextSet,
                    onCheckedChange = { on -> onChangeSettings { it.copy(autoNextSet = on) } },
                )
            }
        }
        SetNotes(info, ui, records[info.row.entry.exerciseId].orEmpty(), lastTime[info.row.entry.exerciseId].orEmpty(), settings)
        Spacer(Modifier.navigationBarsPadding().height(4.dp))
    }
}

/** Small reminders while doing an exercise: the best set ever and the set just done (or last time's). */
@Composable
private fun SetNotes(
    info: SetInfo,
    ui: WorkoutUi,
    records: List<com.stoicstrides.exercitium.domain.PersonalBest>,
    lastTime: List<WorkoutSet>,
    settings: AppSettings,
) {
    val c = Ex.colors
    val type = info.row.exerciseType
    fun text(set: WorkoutSet) = WorkoutLogic.summary(type, set, settings.gymWeightUnit, settings.distanceUnit)
    val bestPb = records.firstOrNull {
        it.kind == com.stoicstrides.exercitium.domain.PbKind.HEAVIEST || it.kind == com.stoicstrides.exercitium.domain.PbKind.LIGHTEST
    } ?: records.firstOrNull()
    val best = bestPb?.set
    val bestWhen = bestPb?.let {
        val day = java.time.LocalDate.ofEpochDay(it.epochDay)
        if (day == java.time.LocalDate.now()) "today" else day.format(java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale.UK))
    }
    val previousHere = ui.setsFor(info.row.entry.id).lastOrNull { it.isDone }
    val previous = previousHere ?: lastTime.lastOrNull()
    if (best == null && previous == null) return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(c.surface)
            .border(1.dp, c.outline, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        if (best != null) {
            Column(Modifier.weight(1f)) {
                MutedText("Best ever \u00b7 $bestWhen")
                Text(text(best), style = Ex.type.bodySmall, color = c.text)
            }
        }
        if (previous != null) {
            Column(Modifier.weight(1f)) {
                MutedText(if (previousHere != null) "Previous set" else "Last time")
                Text(text(previous), style = Ex.type.bodySmall, color = c.text)
            }
        }
    }
}

// ---------------------------------------------------------------- "How many reps?"

@Composable
private fun AskStep(
    info: SetInfo,
    vm: WorkoutViewModel,
    settings: AppSettings,
    onMenu: (SetInfo, MenuAction) -> Unit,
    onDialog: (WorkoutDialog) -> Unit,
) {
    val c = Ex.colors
    val snacks = LocalSnacks.current
    val set = info.set
    val distance = info.row.exerciseType == ExerciseType.DISTANCE_TIME
    val target = info.row.exerciseTargetPace
    val pace = WorkoutLogic.secondsPerRep(set)
    val tooFast = WorkoutLogic.tooFast(set, target)
    val view = LocalView.current
    LaunchedEffect(tooFast) { if (tooFast) Haptics.press(view) }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 8.dp)) {
        StepHeader(info, onMenu, canSwap = false, hasPrevious = false, showCounter = true)
        Spacer(Modifier.height(12.dp))
        ExCard(title = if (distance) "How far?" else "How many reps?") {
            FieldStepper(set, if (distance) SetField.DISTANCE else SetField.REPS, settings, vm) { id, f ->
                onDialog(WorkoutDialog.Entry(id, f))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Set time ${Units.formatDuration(set.durationSec ?: 0)}",
                    style = Ex.type.body,
                    color = c.text,
                    modifier = Modifier.weight(1f),
                )
                ExButton("Change", onClick = { onDialog(WorkoutDialog.Entry(set.id, SetField.DURATION)) }, kind = ButtonKind.Quiet)
            }
            if (info.row.exerciseType == ExerciseType.WEIGHT_REPS) {
                MutedText("Weight ${Units.formatGymWeight(set.weightKg ?: 0.0, settings.gymWeightUnit)}")
            }
            if (pace != null) {
                Text(
                    "${Units.formatNumber(pace, 1)} s per rep",
                    style = Ex.type.title,
                    color = if (tooFast) c.danger else c.text,
                )
                if (tooFast && target != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = c.danger, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Faster than your ${Units.formatNumber(target, 1)} s target. Slow it down.",
                            style = Ex.type.body,
                            color = c.danger,
                        )
                    }
                } else if (target != null) {
                    MutedText("On pace (target ${Units.formatNumber(target, 1)} s per rep)")
                } else {
                    MutedText("Set a target pace for this exercise from the ⋮ menu to get warnings.")
                }
            }
        }
        Spacer(Modifier.weight(1f))
        ExButton(
            "Discard this time",
            onClick = { vm.discardTiming(set.id) },
            kind = ButtonKind.Quiet,
            modifier = Modifier.fillMaxWidth(),
        )
        ExButton(
            "Save set",
            icon = Icons.Filled.Check,
            haptic = Haptics::confirm,
            onClick = {
                vm.saveSet(set.id, settings)
                snacks.show("Set saved", "Undo") { vm.undoSave(set.id) }
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .navigationBarsPadding()
                .padding(bottom = 12.dp),
        )
    }
}

// ---------------------------------------------------------------- The big timer

/** A big ring: tap to start or stop. Breathes gently while waiting to start. */
@Composable
private fun BigTimer(
    time: String,
    label: String,
    fraction: Float,
    pulse: Boolean,
    onTap: (() -> Unit)?,
    hint: String? = null,
    topLabel: String? = null,
) {
    val c = Ex.colors
    val view = LocalView.current
    val reduced = Ex.reducedMotion
    val interaction = remember { MutableInteractionSource() }
    val press by rememberPressScale(interaction, 0.95f)
    val breathing = rememberInfiniteTransition(label = "breathe")
    val breathe by breathing.animateFloat(
        initialValue = 1f,
        targetValue = if (pulse && !reduced) 1.025f else 1f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "breatheScale",
    )

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val d = min(maxWidth, maxHeight) * 0.92f
        Box(
            modifier = Modifier
                .size(d)
                .graphicsLayer {
                    scaleX = press * breathe
                    scaleY = press * breathe
                }
                .clip(CircleShape)
                .then(
                    if (onTap != null) {
                        Modifier.clickable(interactionSource = interaction, indication = ripple(), role = Role.Button, onClickLabel = label.lowercase()) {
                            Haptics.confirm(view)
                            onTap()
                        }
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 14.dp.toPx()
                val inset = stroke / 2
                val arc = Size(size.width - stroke, size.height - stroke)
                drawCircle(c.surface, radius = size.minDimension / 2 - stroke)
                drawArc(c.accentSoft, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
                drawArc(c.accent, -90f, 360f * fraction, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (topLabel != null) Text(topLabel, style = Ex.type.label.copy(fontSize = 18.sp), color = c.textMuted)
                Text(time, style = Ex.type.number.copy(fontSize = (d.value * 0.2f).sp, lineHeight = (d.value * 0.22f).sp), color = c.text)
                Text(label, style = Ex.type.label.copy(fontSize = 20.sp, letterSpacing = 0.2.em), color = c.accent)
                if (hint != null) Text(hint, style = Ex.type.bodySmall, color = c.textMuted)
            }
        }
    }
}
