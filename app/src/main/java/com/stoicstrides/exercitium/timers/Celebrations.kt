package com.stoicstrides.exercitium.timers

import com.stoicstrides.exercitium.data.db.Exercise
import com.stoicstrides.exercitium.data.db.WorkoutSet
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Something worth celebrating on screen. */
sealed interface Celebration {
    data class Record(val exercise: Exercise, val set: WorkoutSet) : Celebration
    /** [volumeKg] is every ticked weight times its reps, leaving out assisted exercises. */
    data class Finished(val routineName: String?, val sets: Int, val minutes: Long, val volumeKg: Double = 0.0, val exercises: Int = 0) : Celebration
}

/** Passes celebrations from wherever they happen (including a timer ending) to the screen. */
class Celebrations {
    private val _events = MutableSharedFlow<Celebration>(extraBufferCapacity = 4)
    val events: SharedFlow<Celebration> = _events.asSharedFlow()

    fun record(exercise: Exercise, set: WorkoutSet) {
        _events.tryEmit(Celebration.Record(exercise, set))
    }

    fun finished(routineName: String?, sets: Int, minutes: Long, volumeKg: Double = 0.0, exercises: Int = 0) {
        _events.tryEmit(Celebration.Finished(routineName, sets, minutes, volumeKg, exercises))
    }
}
