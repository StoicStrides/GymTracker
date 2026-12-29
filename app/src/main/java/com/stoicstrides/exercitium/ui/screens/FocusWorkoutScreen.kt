package com.stoicstrides.exercitium.ui.screens

import com.stoicstrides.exercitium.ui.glass.Pane
import com.stoicstrides.exercitium.ui.glass.plate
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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import com.stoicstrides.exercitium.ui.glass.DropdownMenu
import com.stoicstrides.exercitium.ui.components.DropdownMenuItem
import androidx.compose.material3.Icon
import com.stoicstrides.exercitium.ui.components.IconButton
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
import com.stoicstrides.exercitium.ui.components.sharedCard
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
    page: androidx.compose.animation.AnimatedVisibilityScope,
) {
    val c = Ex.colors
    val step by vm.focus.collectAsStateWithLifecycle()
    val lastTime by vm.lastTime.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<WorkoutDialog?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    val reduced = Ex.reducedMotion
    val feel = Ex.feel
    val snacks = LocalSnacks.current

    val timing by vm.timers.state.collectAsStateWithLifecycle()
    KeepScreenOn(timing.countdown != null || timing.stopwatch != null, listOf(ui.sets, timing, step))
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

        AlertsOffNote(vm.timers, settings, ui.workout.id)
        val current = step
        if (current != null) {
            AnimatedContent(
                targetState = current,
                contentKey = { stepKey(it) },
                transitionSpec = {
                    if (reduced) {
                        fadeIn(tween(Motion.QUICK)) togetherWith fadeOut(tween(Motion.QUICK))
                    } else {
                        val from = initialState.exerciseEntryId()
                        val to = targetState.exerciseEntryId()
                        if (from != null && to != null) {
                            // From one exercise to the next: the page moves along with the list.
                            val order = ui.exercises.sortedBy { it.entry.position }.map { it.entry.id }
                            val dir = if (order.indexOf(to) >= order.indexOf(from)) 1 else -1
                            (slideInHorizontally(feel.slide()) { w -> dir * w } + fadeIn(tween(Motion.MEDIUM))) togetherWith
                                (slideOutHorizontally(feel.slide()) { w -> -dir * w } + fadeOut(tween(Motion.MEDIUM)))
                        } else {
                            // Between the list and an exercise, the card itself does the moving.
                            fadeIn(tween(Motion.MEDIUM)) togetherWith fadeOut(tween(Motion.MEDIUM))
                        }
                    }
                },
                modifier = Modifier.weight(1f).fillMaxWidth().then(current.exerciseEntryId()?.let { Modifier.sharedCard("overview-$it", page) } ?: Modifier),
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
                        page = this@AnimatedContent,
                    )
                    else -> Box(Modifier.fillMaxSize().sharedCard("pick-${st.exerciseEntryId()}", this@AnimatedContent)) {
                        SetPage(st, ui, vm, settings, lastTime, onMenu, gymVm::updateSettings) { dialog = it }
                    }
                }
            }
        }
    }

    WorkoutDialogHost(dialog, { dialog = it }, ui, vm, gymVm, settings, allExercises, onClose)
}

/** Every step of an exercise shares a key, so its page stays put and only its parts move. */
private fun stepKey(step: FocusStep): String = step.exerciseEntryId()?.let { "exercise-$it" } ?: "pick"

private fun FocusStep.exerciseEntryId(): Long? = when (this) {
    is FocusStep.PickExercise -> null
    is FocusStep.Ready -> info.row.entry.id
    is FocusStep.Running -> info.row.entry.id
    is FocusStep.Ask -> info.row.entry.id
    is FocusStep.Rest -> next.row.entry.id
}

internal enum class MenuAction { ChooseAnother, Skip, Swap, Edit, DeleteSet, DeletePrevious }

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
    page: androidx.compose.animation.AnimatedVisibilityScope,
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
                ExerciseChoice(row, ui.setsFor(row.entry.id), Modifier.sharedCard("pick-${row.entry.id}", page)) { onChoose(row.entry.id) }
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
private fun ExerciseChoice(row: WorkoutExerciseRow, sets: List<WorkoutSet>, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Ex.colors
    val view = LocalView.current
    val interaction = remember { MutableInteractionSource() }
    val scale by rememberPressScale(interaction, 0.97f)
    val done = sets.count { it.isDone }
    val complete = sets.isNotEmpty() && done == sets.size
    val skipped = row.entry.status == ExerciseStatus.SKIPPED
    val shape = Ex.shapes.card
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .plate(shape, if (complete) c.accentSoft else c.surface, if (complete) Pane.RAISED else Pane.CARD, if (complete) c.accent else c.outline, Ex.shapes.cardBorder)
            .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button) {
                Haptics.press(view)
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
                Modifier.size(32.dp).plate(CircleShape, c.accent, Pane.ACCENT),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Check, contentDescription = "Done", tint = c.onAccent, modifier = Modifier.size(20.dp))
            }
        }
    }
}
