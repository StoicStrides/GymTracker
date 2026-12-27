package com.stoicstrides.exercitium.ui

import com.stoicstrides.exercitium.data.StorageTrouble
import kotlinx.coroutines.flow.catch
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.stoicstrides.exercitium.ExercitiumApp
import com.stoicstrides.exercitium.data.GymRepository
import com.stoicstrides.exercitium.data.db.Exercise
import com.stoicstrides.exercitium.data.db.RoutineExercise
import com.stoicstrides.exercitium.data.db.Workout
import com.stoicstrides.exercitium.data.db.WorkoutExerciseRow
import com.stoicstrides.exercitium.data.db.WorkoutSet
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.domain.SetField
import com.stoicstrides.exercitium.domain.Stats
import com.stoicstrides.exercitium.domain.FocusLogic
import com.stoicstrides.exercitium.domain.FocusStep
import com.stoicstrides.exercitium.domain.SetInfo
import com.stoicstrides.exercitium.timers.CountdownKind
import com.stoicstrides.exercitium.timers.TimerMath
import com.stoicstrides.exercitium.timers.TimerController
import com.stoicstrides.exercitium.domain.WorkoutLogic
import com.stoicstrides.exercitium.domain.units.DistanceUnit
import com.stoicstrides.exercitium.domain.units.GymWeightUnit
import com.stoicstrides.exercitium.domain.units.Units
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private fun CreationExtras.container() =
    (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as ExercitiumApp).container

private fun CreationExtras.gym(): GymRepository = container().gym

private val sharing = SharingStarted.WhileSubscribed(5_000)

/** A first-ever set starts at the bottom of the weight steps (14 kg on a Matrix stack), else 20 kg / 45 lb. */
fun defaultWeightKg(unit: GymWeightUnit, ladder: List<Double> = emptyList()): Double = ladder.firstOrNull { it > 0 } ?: when (unit) {
    GymWeightUnit.KILOGRAMS -> 20.0
    GymWeightUnit.POUNDS -> Units.lbToKg(45.0)
}

/** Lists and actions shared by the Today and Routines tabs. */
class GymViewModel(
    private val repo: GymRepository,
    private val settingsRepo: com.stoicstrides.exercitium.data.settings.SettingsRepository,
    private val settingsNow: StateFlow<AppSettings>,
) : ViewModel(safeScope()) {
    val exercises = repo.dao.observeExercises().stateIn(viewModelScope, sharing, emptyList())
    val routines = repo.dao.observeRoutines().stateIn(viewModelScope, sharing, emptyList())
    val activeWorkout: StateFlow<Workout?> = repo.dao.observeActiveWorkout().stateIn(viewModelScope, sharing, null)
    val recentWorkouts = repo.dao.observeRecentWorkouts(12).stateIn(viewModelScope, sharing, emptyList())

    fun startWorkout(routineId: Long?, unit: GymWeightUnit, onStarted: (Long) -> Unit) {
        viewModelScope.launch { onStarted(repo.startWorkout(routineId, defaultWeightKg(unit, settingsNow.value.weightStepsKg))) }
    }

    /** Gym days this week (Monday to Sunday). */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val weekGymDays: StateFlow<Int> by lazy {
        today.flatMapLatest { day ->
            val (mon, sun) = Stats.weekOf(day)
            repo.dao.observeGymDayCount(mon.toEpochDay(), sun.toEpochDay())
        }.stateIn(viewModelScope, sharing, 0)
    }

    private val _today = MutableStateFlow(java.time.LocalDate.now())

    /** The date, kept right when the app stays open past midnight or the phone changes time zone. */
    val today: StateFlow<java.time.LocalDate> = _today

    fun refreshToday() {
        _today.value = java.time.LocalDate.now()
    }

    fun workoutDays(month: java.time.YearMonth) =
        repo.dao.observeWorkoutDays(month.atDay(1).toEpochDay(), month.atEndOfMonth().toEpochDay())
            .catch { e -> if (StorageTrouble.isStorage(e)) StorageTrouble.report(e) else throw e }

    fun backfill(routineId: Long?, epochDay: Long, unit: GymWeightUnit, onCreated: (Long) -> Unit) {
        viewModelScope.launch { onCreated(repo.backfillWorkout(routineId, epochDay, defaultWeightKg(unit, settingsNow.value.weightStepsKg))) }
    }

    fun createRoutine(onCreated: (Long) -> Unit) {
        viewModelScope.launch { onCreated(repo.createRoutine("New routine")) }
    }

    fun saveExercise(exercise: Exercise, onSaved: (Long) -> Unit = {}) {
        viewModelScope.launch {
            if (exercise.id == 0L) onSaved(repo.createExercise(exercise))
            else {
                repo.updateExercise(exercise)
                onSaved(exercise.id)
            }
        }
    }

    fun removeExercise(id: Long) {
        viewModelScope.launch { repo.removeExercise(id) }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { settingsRepo.update(transform) }
    }

    suspend fun isExerciseUsed(id: Long): Boolean = repo.isExerciseUsed(id)

    suspend fun exercise(id: Long): Exercise? = repo.dao.exercise(id)

    companion object {
        val Factory = viewModelFactory { initializer { GymViewModel(gym(), container().settings, container().settingsNow) } }
    }
}

class RoutineEditorViewModel(private val repo: GymRepository, val routineId: Long) : ViewModel(safeScope()) {
    val routine = repo.dao.observeRoutine(routineId).stateIn(viewModelScope, sharing, null)
    val items = repo.dao.observeRoutineItems(routineId).stateIn(viewModelScope, sharing, emptyList())

    /** Ticked sets of every exercise in the routine, for the routine's progress graph. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val histories: StateFlow<Map<Long, List<com.stoicstrides.exercitium.data.db.ExerciseSetRow>>> =
        repo.dao.observeRoutineItems(routineId)
            .map { list -> list.map { it.entry.exerciseId }.distinct() }
            .distinctUntilChanged()
            .flatMapLatest { ids ->
                if (ids.isEmpty()) flowOf(emptyMap())
                else combine(ids.map { id -> repo.dao.observeExerciseHistory(id).map { id to it } }) { it.toMap() }
            }
            .stateIn(viewModelScope, sharing, emptyMap())

    fun rename(name: String) = viewModelScope.launch { repo.renameRoutine(routineId, name) }
    fun add(exerciseId: Long) = viewModelScope.launch { repo.addToRoutine(routineId, exerciseId) }
    fun remove(entry: RoutineExercise) = viewModelScope.launch { repo.removeFromRoutine(entry) }
    fun move(entry: RoutineExercise, direction: Int) = viewModelScope.launch { repo.moveInRoutine(routineId, entry.id, direction) }
    fun setTargetSets(entry: RoutineExercise, sets: Int) = viewModelScope.launch { repo.setTargetSets(entry, sets) }
    fun archive(onDone: () -> Unit) = viewModelScope.launch {
        repo.archiveRoutine(routineId)
        onDone()
    }

    companion object {
        fun factory(id: Long) = viewModelFactory { initializer { RoutineEditorViewModel(gym(), id) } }
    }
}

data class WorkoutUi(
    val workout: Workout,
    val exercises: List<WorkoutExerciseRow>,
    val sets: List<WorkoutSet>,
) {
    val active: Boolean get() = workout.endedAt == null
    /** The last time anything was done in it. */
    val lastDone: Long get() = sets.mapNotNull { it.completedAt }.maxOrNull() ?: workout.startedAt
    /** Still open, though nothing has been done for hours: most likely it was never finished. */
    fun leftOpen(now: Long): Boolean = active && now - lastDone > LEFT_OPEN_MS
    fun setsFor(workoutExerciseId: Long) = sets.filter { it.workoutExerciseId == workoutExerciseId }.sortedBy { it.position }
    /** Everything lifted so far: weight times reps. Assistance isn't weight lifted, so it doesn't count. */
    val volumeKg: Double get() = WorkoutLogic.volumeKg(sets, exercises.filter { it.exerciseInverted }.map { it.entry.id }.toSet())
    fun rowForSet(set: WorkoutSet) = exercises.firstOrNull { it.entry.id == set.workoutExerciseId }
}

/** Six hours: longer than any workout, shorter than a night. */
const val LEFT_OPEN_MS = 6 * 3_600_000L

sealed interface WorkoutState {
    data object Loading : WorkoutState
    data object Gone : WorkoutState
    data class Ready(val ui: WorkoutUi) : WorkoutState
}

class WorkoutViewModel(
    private val repo: GymRepository,
    val workoutId: Long,
    val timers: TimerController,
    private val settingsNow: StateFlow<AppSettings>,
) : ViewModel(safeScope()) {

    /** Every ticked set of each exercise in this workout, by exercise id, oldest first. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val histories: StateFlow<Map<Long, List<com.stoicstrides.exercitium.data.db.ExerciseSetRow>>> =
        repo.dao.observeWorkoutExercises(workoutId)
            .map { rows -> rows.map { it.entry.exerciseId }.distinct() }
            .distinctUntilChanged()
            .flatMapLatest { ids ->
                if (ids.isEmpty()) flowOf(emptyMap())
                else combine(ids.map { id -> repo.dao.observeExerciseHistory(id).map { id to it } }) { it.toMap() }
            }
            .stateIn(viewModelScope, sharing, emptyMap())

    /** Personal bests for each exercise in this workout, kept up to date as sets are ticked. */
    val records: StateFlow<Map<Long, List<com.stoicstrides.exercitium.domain.PersonalBest>>> =
        combine(repo.dao.observeWorkoutExercises(workoutId), histories) { rows, all ->
            rows.associate { r ->
                r.entry.exerciseId to Stats.personalBests(r.exerciseType, all[r.entry.exerciseId].orEmpty(), r.exerciseInverted)
            }
        }.stateIn(viewModelScope, sharing, emptyMap())

    val state: StateFlow<WorkoutState> = combine(
        repo.dao.observeWorkout(workoutId),
        repo.dao.observeWorkoutExercises(workoutId),
        repo.dao.observeWorkoutSets(workoutId),
    ) { w, e, s -> if (w == null) WorkoutState.Gone else WorkoutState.Ready(WorkoutUi(w, e, s)) }
        .stateIn(viewModelScope, sharing, WorkoutState.Loading)

    private val chosenSetId = MutableStateFlow<Long?>(null)

    /** The set in the editor: the one tapped, or in an active workout the next one to do. */
    val selectedSetId: StateFlow<Long?> = combine(state, chosenSetId) { st, chosen ->
        val ui = (st as? WorkoutState.Ready)?.ui ?: return@combine null
        when {
            chosen != null && ui.sets.any { it.id == chosen } -> chosen
            ui.active -> WorkoutLogic.nextSetToDo(ui.exercises.map { it.entry }, ui.sets, null)
            else -> null
        }
    }.stateIn(viewModelScope, sharing, null)

    private val _lastTime = MutableStateFlow<Map<Long, List<WorkoutSet>>>(emptyMap())
    /** Last time's ticked sets, by exercise id. */
    val lastTime: StateFlow<Map<Long, List<WorkoutSet>>> = _lastTime

    init {
        viewModelScope.launch {
            repo.dao.observeWorkoutExercises(workoutId)
                .map { rows -> rows.map { it.entry.exerciseId }.toSet() }
                .distinctUntilChanged()
                .collect { ids -> _lastTime.value = ids.associateWith { repo.lastTime(it, workoutId) } }
        }
    }

    private fun ui(): WorkoutUi? = (state.value as? WorkoutState.Ready)?.ui

    fun select(setId: Long?) {
        chosenSetId.value = setId
    }

    /**
     * Ticks a set and moves the editor on to the next set still to do.
     * Starts the rest timer when auto-start is on and sets remain.
     */
    fun tick(setId: Long, settings: AppSettings) {
        val ui = ui()
        viewModelScope.launch {
            // Ticked by hand while it was being timed: the timer has done its job.
            val t = timers.state.value
            if (t.stopwatch?.setId == setId) timers.finishStopwatch(settings.stopOffsetSeconds)
            if (t.countdown?.kind == CountdownKind.SET && t.countdown.setId == setId) timers.stopCountdown()
            if (t.askSetId == setId) timers.clearAsk()
            repo.setDone(setId, true)
            repo.newRecord(setId)?.let { (exercise, set) -> timers.celebrations.record(exercise, set) }
            if (ui != null && ui.active) {
                val after = ui.sets.map { if (it.id == setId) it.copy(completedAt = 1L) else it }
                val next = WorkoutLogic.nextSetToDo(ui.exercises.map { it.entry }, after, setId)
                chosenSetId.value = next
                if (next != null && settings.autoRest) timers.startRest(settings.restSeconds, workoutId, next)
            }
        }
    }

    // ---- Focused flow ----

    private val currentExercise = MutableStateFlow<Long?>(null)

    /** The one step the focused screen shows. Null while loading. */
    val focus: StateFlow<FocusStep?> = combine(state, timers.state, currentExercise) { st, t, cur ->
        (st as? WorkoutState.Ready)?.ui?.let { FocusLogic.step(it.exercises, it.sets, t, cur, t.askSetId) }
    }.stateIn(viewModelScope, sharing, null)

    /** Picks the exercise to do next. A finished exercise gets one more set. */
    fun chooseExercise(workoutExerciseId: Long, unit: GymWeightUnit) {
        viewModelScope.launch {
            val we = repo.dao.workoutExercise(workoutExerciseId) ?: return@launch
            if (we.status != com.stoicstrides.exercitium.data.db.ExerciseStatus.ACTIVE) repo.setSkipped(we.id, false)
            if (repo.dao.setsFor(we.id).none { !it.isDone }) repo.addSet(we.id, defaultWeightKg(unit, settingsNow.value.weightStepsKg))
            currentExercise.value = we.id
            // During a rest, the rest now leads into this exercise.
            timers.setRestNext(repo.dao.setsFor(we.id).firstOrNull { !it.isDone }?.id)
        }
    }

    /** Moves to another exercise that still has sets to do, without changing anything in it. */
    fun goToExercise(workoutExerciseId: Long) {
        viewModelScope.launch {
            val next = repo.dao.setsFor(workoutExerciseId).firstOrNull { !it.isDone } ?: return@launch
            currentExercise.value = workoutExerciseId
            timers.setRestNext(next.id)
        }
    }

    fun setWeightPicker(exerciseId: Long, picker: com.stoicstrides.exercitium.data.db.WeightPicker?) {
        viewModelScope.launch { repo.setWeightPicker(exerciseId, picker) }
    }

    /** Back to "What's next?" without doing anything. */
    fun pickAnotherExercise() {
        currentExercise.value = FocusLogic.PICK
    }

    /** Starts timing a set: count-up for reps and distance, countdown for timed exercises. */
    fun startSet(info: SetInfo, settings: AppSettings) {
        if (timers.state.value.countdown?.kind == CountdownKind.REST) timers.stopCountdown()
        currentExercise.value = info.row.entry.id
        if (info.row.exerciseType == com.stoicstrides.exercitium.data.db.ExerciseType.TIME) {
            viewModelScope.launch { timers.startSetTimer(info.set.id, workoutId, settings.countInSeconds) }
        } else {
            timers.startStopwatch(info.set.id, workoutId, settings.countInSeconds)
        }
    }

    /**
     * Stops the set's timer. Reps and distance sets then ask for the count; a timed set
     * stopped early keeps the time actually held and is ticked.
     */
    fun stopSet(info: SetInfo, settings: AppSettings) {
        val t = timers.state.value
        viewModelScope.launch {
            val cd = t.countdown
            if (t.stopwatch?.setId == info.set.id) {
                timers.finishStopwatch(settings.stopOffsetSeconds, ask = true)
            } else if (cd != null && cd.kind == CountdownKind.SET && cd.setId == info.set.id) {
                // Nothing held (a slip of the finger): back to START, and nothing is logged.
                val held = timers.stopHold(settings.stopOffsetSeconds) ?: return@launch
                repo.editSet(info.set.id) { it.copy(durationSec = held) }
                tick(info.set.id, settings)
            }
        }
    }
    /** Throws away the running timer for this set. */
    fun cancelSetTiming(info: SetInfo) {
        val t = timers.state.value
        if (t.stopwatch?.setId == info.set.id) timers.cancelStopwatch()
        val cd = t.countdown
        if (cd != null && cd.kind == CountdownKind.SET && cd.setId == info.set.id) timers.stopCountdown()
        if (t.askSetId == info.set.id) timers.clearAsk()
    }

    /** Saves the reps (or distance) answer, ticks the set and starts the rest. */
    fun saveSet(setId: Long, settings: AppSettings) {
        timers.clearAsk()
        tick(setId, settings)
    }

    /** Throws away an accidental timing: the set goes back to its START screen. */
    fun discardTiming(setId: Long) {
        timers.clearAsk()
        viewModelScope.launch { repo.editSet(setId) { it.copy(durationSec = null) } }
    }

    fun moveSet(setId: Long, toIndex: Int) {
        viewModelScope.launch { repo.moveSet(setId, toIndex) }
    }

    fun moveExercise(workoutExerciseId: Long, toIndex: Int) {
        viewModelScope.launch { repo.moveWorkoutExercise(workoutExerciseId, toIndex) }
    }

    /** Undo for a saved set: untick it, cancel the rest and ask again. */
    fun undoSave(setId: Long) {
        if (timers.state.value.countdown?.kind == CountdownKind.REST) timers.stopCountdown()
        untick(setId)
        timers.ask(setId)
    }

    fun startSetTimer(set: WorkoutSet, settings: AppSettings) {
        ui()?.rowForSet(set) ?: return
        viewModelScope.launch { timers.startSetTimer(set.id, workoutId, settings.countInSeconds) }
    }

    fun finishStopwatch(settings: AppSettings) {
        viewModelScope.launch {
            val setId = timers.state.value.stopwatch?.setId
            timers.finishStopwatch(settings.stopOffsetSeconds)
            if (setId != null) chosenSetId.value = setId
        }
    }

    fun untick(setId: Long) {
        viewModelScope.launch { repo.setDone(setId, false) }
        chosenSetId.value = setId
    }

    fun step(set: WorkoutSet, field: SetField, steps: Int, settings: AppSettings) {
        val row = ui()?.rowForSet(set) ?: return
        viewModelScope.launch {
            repo.editSet(set.id) {
                val rungs = com.stoicstrides.exercitium.domain.RungLogic.forPicker(
                    row.exercisePicker ?: settings.weightPicker, settings.weightStepsKg, settings.gymWeightUnit,
                    histories.value[row.entry.exerciseId].orEmpty(), listOfNotNull(it.weightKg),
                    removedAt = { kg -> settings.weightRemovedAt(row.entry.exerciseId, kg) },
                )
                WorkoutLogic.step(
                    it, field, steps, settings.gymWeightUnit, settings.distanceUnit,
                    WorkoutLogic.durationStep(row.exerciseType), rungs.all,
                )
            }
        }
    }

    /** Sets one field to a typed value, already converted to canonical units. */
    fun setValue(setId: Long, field: SetField, value: Double) {
        viewModelScope.launch {
            repo.editSet(setId) {
                when (field) {
                    SetField.WEIGHT -> it.copy(weightKg = value)
                    SetField.REPS -> it.copy(reps = value.toInt())
                    SetField.DURATION -> it.copy(durationSec = value.toInt())
                    SetField.DISTANCE -> it.copy(distanceM = value)
                }
            }
        }
    }

    fun deleteSet(setId: Long, onDeleted: (WorkoutSet) -> Unit) {
        viewModelScope.launch {
            repo.deleteSet(setId)?.let(onDeleted)
            timers.forgetMissingSets()
        }
    }

    fun restoreSet(set: WorkoutSet) {
        viewModelScope.launch { repo.restoreSet(set) }
    }

    fun addSet(workoutExerciseId: Long, unit: GymWeightUnit) {
        viewModelScope.launch {
            val id = repo.addSet(workoutExerciseId, defaultWeightKg(unit, settingsNow.value.weightStepsKg))
            if (id > 0) chosenSetId.value = id
        }
    }

    fun addExercise(exerciseId: Long, unit: GymWeightUnit) {
        viewModelScope.launch { repo.addExerciseToWorkout(workoutId, exerciseId, defaultWeightKg(unit, settingsNow.value.weightStepsKg)) }
    }

    fun swap(workoutExerciseId: Long, exerciseId: Long, unit: GymWeightUnit) {
        viewModelScope.launch {
            repo.swapExercise(workoutExerciseId, exerciseId, defaultWeightKg(unit, settingsNow.value.weightStepsKg))
            timers.forgetMissingSets()
            chosenSetId.value = null
        }
    }

    fun setSkipped(workoutExerciseId: Long, skipped: Boolean, reason: String? = null) {
        viewModelScope.launch {
            repo.setSkipped(workoutExerciseId, skipped, reason)
            chosenSetId.value = null
        }
    }

    fun removeExercise(workoutExerciseId: Long) {
        viewModelScope.launch {
            repo.removeFromWorkout(workoutExerciseId)
            timers.forgetMissingSets()
        }
    }

    fun finish(onDone: () -> Unit) {
        val ui = ui()
        viewModelScope.launch {
            repo.finishWorkout(workoutId)
            timers.stopFor(workoutId)
            if (ui != null) {
                val minutes = ((System.currentTimeMillis() - ui.workout.startedAt) / 60_000).coerceAtLeast(0)
                timers.celebrations.finished(
                    ui.workout.routineName, ui.sets.count { it.isDone }, minutes, ui.volumeKg,
                    ui.sets.filter { it.isDone }.map { it.workoutExerciseId }.distinct().size,
                )
            }
            onDone()
        }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            repo.deleteWorkout(workoutId)
            timers.stopFor(workoutId)
            onDone()
        }
    }

    // ---- A workout left open from another day ----

    fun beginToday() {
        viewModelScope.launch { repo.beginToday(workoutId) }
    }

    /**
     * Finishes a workout that was left open, as of the last set done in it. With [startAgain], the same
     * routine then starts fresh today, and [onDone] gets the new workout.
     */
    fun finishOld(startAgain: Boolean, onDone: (Long?) -> Unit) {
        val ui = ui() ?: return
        viewModelScope.launch {
            repo.finishWorkout(workoutId, ui.lastDone)
            timers.stopFor(workoutId)
            val s = settingsNow.value
            onDone(if (startAgain) repo.startWorkout(ui.workout.routineId, defaultWeightKg(s.gymWeightUnit, s.weightStepsKg)) else null)
        }
    }

    companion object {
        fun factory(id: Long) = viewModelFactory {
            initializer { WorkoutViewModel(gym(), id, container().timers, container().settingsNow) }
        }
    }
}
