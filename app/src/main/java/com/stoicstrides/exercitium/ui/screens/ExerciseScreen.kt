package com.stoicstrides.exercitium.ui.screens

import com.stoicstrides.exercitium.ui.safeScope
import com.stoicstrides.exercitium.ui.theme.screenBackground
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import com.stoicstrides.exercitium.ui.glass.DropdownMenu
import com.stoicstrides.exercitium.ui.components.DropdownMenuItem
import androidx.compose.material3.Icon
import com.stoicstrides.exercitium.ui.components.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.ViewModelProvider
import com.stoicstrides.exercitium.ExercitiumApp
import com.stoicstrides.exercitium.data.GymRepository
import com.stoicstrides.exercitium.data.db.Goal
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.domain.Metric
import com.stoicstrides.exercitium.domain.Stats
import com.stoicstrides.exercitium.domain.ValueKind
import com.stoicstrides.exercitium.domain.WorkoutLogic
import com.stoicstrides.exercitium.domain.label
import com.stoicstrides.exercitium.domain.metricsFor
import com.stoicstrides.exercitium.domain.units.Units
import com.stoicstrides.exercitium.ui.GymViewModel
import com.stoicstrides.exercitium.ui.components.ButtonKind
import com.stoicstrides.exercitium.ui.components.DurationEntryDialog
import com.stoicstrides.exercitium.ui.components.ExButton
import com.stoicstrides.exercitium.ui.components.ExCard
import com.stoicstrides.exercitium.ui.components.LineChart
import com.stoicstrides.exercitium.ui.components.MutedText
import com.stoicstrides.exercitium.ui.components.NumberEntryDialog
import com.stoicstrides.exercitium.ui.components.TopBar
import com.stoicstrides.exercitium.ui.theme.Ex
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ExerciseViewModel(private val repo: GymRepository, val exerciseId: Long) : ViewModel(safeScope()) {
    private val sharing = SharingStarted.WhileSubscribed(5_000)
    val exercise = repo.dao.observeExercise(exerciseId).stateIn(viewModelScope, sharing, null)
    val history = repo.dao.observeExerciseHistory(exerciseId).stateIn(viewModelScope, sharing, null)
    val goals = repo.dao.observeGoals(Goal.SCOPE_EXERCISE, exerciseId).stateIn(viewModelScope, sharing, emptyList())

    fun setGoal(metric: Metric, value: Double?) {
        viewModelScope.launch { repo.setGoal(Goal.SCOPE_EXERCISE, exerciseId, metric.name, value) }
    }

    companion object {
        fun factory(id: Long) = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as ExercitiumApp
                ExerciseViewModel(app.container.gym, id)
            }
        }
    }
}

private enum class Range(val label: String, val days: Long?) { M1("1M", 31), M3("3M", 92), Y1("1Y", 366), ALL("All", null) }

private val dateFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK)

/** One exercise: personal bests, a progress graph with an optional goal, and recent history. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseScreen(
    exerciseId: Long,
    settings: AppSettings,
    gymVm: GymViewModel,
    onClose: () -> Unit,
    onOpenWorkout: (Long) -> Unit,
) {
    val vm: ExerciseViewModel = viewModel(key = "exercise-$exerciseId", factory = ExerciseViewModel.factory(exerciseId))
    val exercise by vm.exercise.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val goals by vm.goals.collectAsStateWithLifecycle()
    val c = Ex.colors
    val e = exercise
    var editing by remember { mutableStateOf(false) }
    var goalDialog by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().screenBackground()) {
        TopBar(
            title = e?.name ?: "",
            subtitle = e?.type?.label(),
            onBack = onClose,
            actions = {
                var open by remember { mutableStateOf(false) }
                androidx.compose.foundation.layout.Box {
                    IconButton(onClick = { open = true }, enabled = e != null) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Exercise options", tint = c.icon)
                    }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        DropdownMenuItem(text = { Text("Edit exercise") }, onClick = {
                            open = false
                            editing = true
                        })
                    }
                }
            },
        )
        val rows = history
        if (e == null || rows == null) return@Column

        val metrics = metricsFor(e.type)
        var metricName by rememberSaveable(e.type) { mutableStateOf(metrics.first().name) }
        val metric = metrics.firstOrNull { it.name == metricName } ?: metrics.first()
        var rangeName by rememberSaveable { mutableStateOf(Range.ALL.name) }
        val range = Range.valueOf(rangeName)
        val fmt: (Double) -> String = { Stats.format(metric.kind, it, settings.gymWeightUnit, settings.distanceUnit) }
        val today = remember { LocalDate.now().toEpochDay() }
        val points = remember(rows, metric, range) {
            Stats.series(rows, metric, e.lowerIsBetter).filter { p -> range.days == null || p.epochDay >= today - range.days }
        }
        val goal = goals.firstOrNull { it.metric == metric.name }?.value

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ExCard(title = "Personal bests") {
                val pbs = remember(rows, e.type, e.lowerIsBetter) { Stats.personalBests(e.type, rows, e.lowerIsBetter) }
                if (pbs.isEmpty()) MutedText("Tick a set and your records start here.")
                pbs.forEach { pb ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(Stats.pbLabel(pb, settings.distanceUnit), style = Ex.type.body, color = c.text)
                            MutedText(
                                LocalDate.ofEpochDay(pb.epochDay).format(dateFormat) + " · " +
                                    WorkoutLogic.summary(e.type, pb.set, settings.gymWeightUnit, settings.distanceUnit),
                            )
                        }
                        Text(
                            Stats.format(Stats.pbKind(pb.kind), pb.value, settings.gymWeightUnit, settings.distanceUnit),
                            style = Ex.type.title,
                            color = c.accent,
                        )
                    }
                }
            }

            ExCard(title = "Progress") {
                if (metrics.size > 1) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        metrics.forEach { m -> Chip(Stats.metricLabel(m, e.lowerIsBetter), m == metric) { metricName = m.name } }
                    }
                }
                val best = remember(points, metric, e.lowerIsBetter) { Stats.bestIndex(points, metric, e.lowerIsBetter) }
                LineChart(points = points, goal = goal, format = fmt, best = best)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Range.entries.forEach { r -> Chip(r.label, r == range) { rangeName = r.name } }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MutedText(if (goal != null) "Goal: ${fmt(goal)}" else "No goal for ${Stats.metricLabel(metric, e.lowerIsBetter).lowercase()}", Modifier.weight(1f))
                    var open by remember { mutableStateOf(false) }
                    androidx.compose.foundation.layout.Box {
                        IconButton(onClick = { open = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Goal options", tint = c.icon)
                        }
                        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                            DropdownMenuItem(text = { Text(if (goal != null) "Change goal" else "Set goal") }, onClick = {
                                open = false
                                goalDialog = true
                            })
                            if (goal != null) {
                                DropdownMenuItem(text = { Text("Remove goal", color = c.danger) }, onClick = {
                                    open = false
                                    vm.setGoal(metric, null)
                                })
                            }
                        }
                    }
                }
            }

            ExCard(title = "Recent") {
                val recent = remember(rows) { rows.groupBy { it.workoutId }.entries.sortedByDescending { it.value.first().epochDay }.take(8) }
                if (recent.isEmpty()) MutedText("No sets yet.")
                recent.forEach { (workoutId, sets) ->
                    ListRow(
                        title = LocalDate.ofEpochDay(sets.first().epochDay).format(dateFormat),
                        subtitle = sets.joinToString(", ") { WorkoutLogic.summary(e.type, it.set, settings.gymWeightUnit, settings.distanceUnit) },
                        onClick = { onOpenWorkout(workoutId) },
                    )
                }
            }
        }

        if (goalDialog) {
            GoalDialog(metric.kind, goal, settings, onDismiss = { goalDialog = false }) { v ->
                goalDialog = false
                vm.setGoal(metric, v)
            }
        }
    }

    if (editing && e != null) {
        val used by produceState<Boolean?>(null, e.id) { value = gymVm.isExerciseUsed(e.id) }
        used?.let { isUsed ->
            ExerciseEditDialog(
                initial = e,
                hasHistory = isUsed,
                onDismiss = { editing = false },
                onSave = {
                    editing = false
                    gymVm.saveExercise(it)
                },
                onRemove = {
                    editing = false
                    gymVm.removeExercise(e.id)
                    onClose()
                },
            )
        }
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    ExButton(
        text,
        onClick = onClick,
        kind = if (selected) ButtonKind.Primary else ButtonKind.Secondary,
        haptic = com.stoicstrides.exercitium.ui.theme.Haptics::tick,
    )
}

/** Goal entry in the person's units, saved canonically. */
@Composable
fun GoalDialog(kind: ValueKind, current: Double?, settings: AppSettings, onDismiss: () -> Unit, onSave: (Double) -> Unit) {
    val gym = settings.gymWeightUnit
    val dist = settings.distanceUnit
    when (kind) {
        ValueKind.WEIGHT -> NumberEntryDialog(
            title = "Goal",
            initial = current?.let { Units.formatGymNumber(it, gym) } ?: "",
            suffix = Units.gymSymbol(gym),
            onDismiss = onDismiss,
            onConfirm = { onSave(Units.gymValueToKg(it, gym)) },
        )
        ValueKind.COUNT -> NumberEntryDialog(
            title = "Goal",
            initial = current?.let { Units.formatNumber(it, 0) } ?: "",
            suffix = "reps",
            wholeNumbersOnly = true,
            onDismiss = onDismiss,
            onConfirm = onSave,
        )
        ValueKind.SECONDS -> NumberEntryDialog(
            title = "Goal pace",
            initial = current?.let { Units.formatNumber(it, 1) } ?: "",
            suffix = "s per rep",
            onDismiss = onDismiss,
            onConfirm = onSave,
        )
        ValueKind.DISTANCE -> NumberEntryDialog(
            title = "Goal",
            initial = current?.let { Units.formatDistanceNumber(it, dist) } ?: "",
            suffix = Units.distanceSymbol(dist),
            onDismiss = onDismiss,
            onConfirm = { onSave(Units.distanceValueToMetres(it, dist)) },
        )
        ValueKind.DURATION -> DurationEntryDialog(
            title = "Goal",
            initialSeconds = current?.toInt() ?: 60,
            onDismiss = onDismiss,
            onConfirm = { onSave(it.toDouble()) },
        )
        ValueKind.RUN_PACE -> DurationEntryDialog(
            title = "Goal pace per ${Units.distanceSymbol(dist)}",
            initialSeconds = current?.let { Stats.paceInUnit(it, dist).toInt() } ?: 360,
            onDismiss = onDismiss,
            onConfirm = { onSave(Stats.paceFromUnit(it.toDouble(), dist)) },
        )
    }
}
