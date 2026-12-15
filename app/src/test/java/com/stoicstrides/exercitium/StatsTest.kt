package com.stoicstrides.exercitium

import com.stoicstrides.exercitium.data.db.ExerciseSetRow
import com.stoicstrides.exercitium.data.db.ExerciseType
import com.stoicstrides.exercitium.data.db.WorkoutSet
import com.stoicstrides.exercitium.domain.ChartPoint
import com.stoicstrides.exercitium.domain.Metric
import com.stoicstrides.exercitium.domain.PbKind
import com.stoicstrides.exercitium.domain.Stats
import com.stoicstrides.exercitium.domain.ValueKind
import com.stoicstrides.exercitium.domain.units.DistanceUnit
import com.stoicstrides.exercitium.domain.units.GymWeightUnit
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsTest {

    private var nextId = 1L
    private fun row(workout: Long, day: Long, weight: Double? = null, reps: Int? = null, sec: Int? = null, metres: Double? = null) =
        ExerciseSetRow(
            set = WorkoutSet(id = nextId++, weightKg = weight, reps = reps, durationSec = sec, distanceM = metres, completedAt = 1),
            epochDay = day,
            workoutId = workout,
        )

    @Test
    fun heaviestAndMostRepsWithTieBreaks() {
        val rows = listOf(
            row(1, 10, 60.0, 8), row(1, 10, 80.0, 3),
            row(2, 12, 80.0, 5), row(2, 12, 40.0, 15),
        )
        val pbs = Stats.personalBests(ExerciseType.WEIGHT_REPS, rows).associateBy { it.kind }
        assertEquals(80.0, pbs[PbKind.HEAVIEST]!!.value, 0.0)
        assertEquals("tie on weight goes to more reps", 5, pbs[PbKind.HEAVIEST]!!.set.reps)
        assertEquals(15.0, pbs[PbKind.MOST_REPS]!!.value, 0.0)
    }

    @Test
    fun aTypoFixedDownwardsStopsBeingARecord() {
        val typo = row(1, 10, 600.0, 5)
        val normal = row(2, 12, 62.5, 5)
        assertEquals(600.0, Stats.personalBests(ExerciseType.WEIGHT_REPS, listOf(typo, normal)).first().value, 0.0)
        val fixed = typo.copy(set = typo.set.copy(weightKg = 60.0))
        assertEquals(62.5, Stats.personalBests(ExerciseType.WEIGHT_REPS, listOf(fixed, normal)).first().value, 0.0)
    }

    @Test
    fun seriesHasOnePointPerWorkoutInDateOrder() {
        val rows = listOf(row(2, 20, 70.0, 5), row(1, 10, 60.0, 8), row(1, 10, 65.0, 6))
        assertEquals(listOf(ChartPoint(10, 65.0), ChartPoint(20, 70.0)), Stats.series(rows, Metric.HEAVIEST))
        assertEquals(listOf(ChartPoint(10, 60.0 * 8 + 65.0 * 6), ChartPoint(20, 350.0)), Stats.series(rows, Metric.VOLUME))
    }

    @Test
    fun repPaceAveragesTimedSetsOnly() {
        val rows = listOf(row(1, 10, 60.0, 8, sec = 24), row(1, 10, 60.0, 8, sec = 16), row(1, 10, 60.0, 8))
        assertEquals(listOf(ChartPoint(10, 2.5)), Stats.series(rows, Metric.REP_PACE))
    }

    @Test
    fun cardioRecords() {
        val rows = listOf(
            row(1, 10, sec = 1500, metres = 5000.0),
            row(2, 11, sec = 1440, metres = 5003.0),
            row(3, 12, sec = 3300, metres = 10000.0),
        )
        val pbs = Stats.personalBests(ExerciseType.DISTANCE_TIME, rows)
        val byKind = pbs.groupBy { it.kind }
        assertEquals(10000.0, byKind[PbKind.LONGEST_DISTANCE]!!.single().value, 0.0)
        assertEquals(1440.0 / 5.003, byKind[PbKind.FASTEST_PACE]!!.single().value, 0.001)
        val at = byKind[PbKind.FASTEST_AT_DISTANCE]!!
        assertEquals(listOf(5000.0, 10000.0), at.map { it.distanceM })
        assertEquals(1440.0, at.first().value, 0.0)
        val pace = Stats.series(rows, Metric.RUN_PACE)
        assertEquals(listOf(10L, 11L, 12L), pace.map { it.epochDay })
        assertEquals(300.0, pace[0].value, 1e-9)
        assertEquals(1440.0 / 5.003, pace[1].value, 1e-9)
        assertEquals(330.0, pace[2].value, 1e-9)
    }

    @Test
    fun formattingFollowsUnits() {
        assertEquals("5:00 /km", Stats.format(ValueKind.RUN_PACE, 300.0, GymWeightUnit.KILOGRAMS, DistanceUnit.KILOMETRES))
        assertEquals("8:02 /mi", Stats.format(ValueKind.RUN_PACE, 300.0, GymWeightUnit.KILOGRAMS, DistanceUnit.MILES))
        assertEquals("220.46 lb", Stats.format(ValueKind.WEIGHT, 100.0, GymWeightUnit.POUNDS, DistanceUnit.KILOMETRES))
        assertEquals(300.0, Stats.paceFromUnit(Stats.paceInUnit(300.0, DistanceUnit.MILES), DistanceUnit.MILES), 1e-9)
    }

    @Test
    fun weekRunsMondayToSunday() {
        val (mon, sun) = Stats.weekOf(LocalDate.of(2026, 12, 7)) // a Monday
        assertEquals(LocalDate.of(2026, 12, 7), mon)
        assertEquals(LocalDate.of(2026, 12, 13), sun)
        assertEquals(LocalDate.of(2026, 12, 7), Stats.weekOf(LocalDate.of(2026, 12, 13)).first)
    }

    @Test
    fun noRowsNoRecords() {
        assertTrue(Stats.personalBests(ExerciseType.TIME, emptyList()).isEmpty())
    }

    @Test
    fun routineProgressInPercent() {
        val up = Stats.progressPercent(listOf(ChartPoint(1, 40.0), ChartPoint(2, 50.0)), Metric.HEAVIEST)
        assertEquals(listOf(0.0, 25.0), up.map { it.value })
        val pace = Stats.progressPercent(listOf(ChartPoint(1, 300.0), ChartPoint(2, 270.0)), Metric.RUN_PACE)
        assertEquals("faster pace counts as progress", 10.0, pace[1].value, 1e-9)
        assertTrue(Stats.progressPercent(emptyList(), Metric.HEAVIEST).isEmpty())
    }

    @Test
    fun assistedExercisesCountLessWeightAsProgress() {
        val rows = listOf(row(1, 10, 40.0, 8), row(2, 12, 32.0, 8), row(3, 14, 36.0, 10))
        val pb = Stats.personalBests(ExerciseType.WEIGHT_REPS, rows, inverted = true).first()
        assertEquals(PbKind.LIGHTEST, pb.kind)
        assertEquals(32.0, pb.value, 0.0)
        val series = Stats.series(rows, Metric.HEAVIEST, inverted = true)
        assertEquals(listOf(40.0, 32.0, 36.0), series.map { it.value })
        assertEquals(20.0, Stats.progressPercent(series, Metric.HEAVIEST, inverted = true)[1].value, 1e-9)
    }

    @Test
    fun newRecordsOnlyWhenBeatingSomething() {
        fun s(id: Long, w: Double? = null, r: Int? = null, sec: Int? = null, m: Double? = null) =
            WorkoutSet(id = id, weightKg = w, reps = r, durationSec = sec, distanceM = m, completedAt = 1)
        val now = s(9, w = 42.0, r = 8)
        assertTrue(Stats.isNewRecord(ExerciseType.WEIGHT_REPS, false, now, listOf(s(1, 40.0, 10), now)))
        assertTrue("first ever is not a record", !Stats.isNewRecord(ExerciseType.WEIGHT_REPS, false, now, listOf(now)))
        assertTrue("equal is not a record", !Stats.isNewRecord(ExerciseType.WEIGHT_REPS, false, now, listOf(s(1, 42.0, 12))))
        assertTrue("assisted: lighter is a record", Stats.isNewRecord(ExerciseType.WEIGHT_REPS, true, s(9, 30.0, 8), listOf(s(1, 32.0, 8))))
        assertTrue(Stats.isNewRecord(ExerciseType.TIME, false, s(9, sec = 70), listOf(s(1, sec = 60))))
        assertTrue("faster pace", Stats.isNewRecord(ExerciseType.DISTANCE_TIME, false, s(9, sec = 1400, m = 5000.0), listOf(s(1, sec = 1500, m = 5000.0))))
    }
}
