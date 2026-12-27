package com.stoicstrides.exercitium

import com.stoicstrides.exercitium.data.db.ExerciseSetRow
import com.stoicstrides.exercitium.data.db.ExerciseType
import com.stoicstrides.exercitium.data.db.WeightPicker
import com.stoicstrides.exercitium.data.db.WorkoutSet
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.data.settings.CelebrationStyle
import com.stoicstrides.exercitium.data.settings.MATRIX_STACK_KG
import com.stoicstrides.exercitium.data.settings.ThemeFamily
import com.stoicstrides.exercitium.data.settings.VibrationLevel
import com.stoicstrides.exercitium.domain.PlateDrop
import com.stoicstrides.exercitium.domain.RungLogic
import com.stoicstrides.exercitium.domain.WorkoutLogic
import com.stoicstrides.exercitium.domain.units.DistanceUnit
import com.stoicstrides.exercitium.domain.units.GymWeightUnit
import com.stoicstrides.exercitium.domain.units.Units
import com.stoicstrides.exercitium.timers.Countdown
import com.stoicstrides.exercitium.timers.CountdownKind
import com.stoicstrides.exercitium.timers.TimerMath
import com.stoicstrides.exercitium.ui.fx.flareAt
import com.stoicstrides.exercitium.ui.fx.restAt
import com.stoicstrides.exercitium.ui.theme.Buzz
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import com.stoicstrides.exercitium.ui.components.Laps
import org.junit.Assert.assertTrue
import org.junit.Test

class RungsTest {
    private val kg = GymWeightUnit.KILOGRAMS
    private fun logged(vararg weights: Double) = weights.mapIndexed { i, w ->
        ExerciseSetRow(WorkoutSet(id = i + 1L, weightKg = w, reps = 8, completedAt = 1), epochDay = i.toLong(), workoutId = 1)
    }

    @Test
    fun aTypedWeightSlotsIntoTheStackInOrder() {
        val r = RungLogic.stack(MATRIX_STACK_KG, emptyList(), listOf(34.0))
        assertEquals(listOf(14.0, 18.0, 23.0, 25.0, 27.0, 32.0, 34.0, 37.0, 39.0, 45.0, 52.0, 59.0), r.all)
        assertTrue(r.isOwn(6))
        assertEquals(6, r.indexOf(34.0))
    }

    @Test
    fun aWeightOnTheMachineIsNeverDoubled() {
        val r = RungLogic.stack(MATRIX_STACK_KG, logged(32.0, 37.0), listOf(32.0))
        assertEquals(MATRIX_STACK_KG, r.all)
        assertTrue(r.own.isEmpty())
    }

    @Test
    fun loggedWeightsStayButOnlyTheLatestFour() {
        val r = RungLogic.stack(MATRIX_STACK_KG, logged(20.0, 20.5, 21.0, 21.5, 22.0, 22.5), emptyList())
        assertEquals(setOf(22.5, 22.0, 21.5, 21.0), r.own)
        assertFalse(20.0 in r.all)
    }

    @Test
    fun aRemovedWeightStaysOffUntilItsLiftedAgain() {
        val removed = { kg: Double -> if (kg == 27.5) 100L else null }
        val before = logged(27.5, 34.5) // both logged at 1
        assertEquals(setOf(34.5), RungLogic.stack(MATRIX_STACK_KG, before, emptyList(), removed).own)
        assertEquals(setOf(34.5), RungLogic.dial(kg, before, emptyList(), removed).own)
        // Chosen again: it's there while it's in use.
        assertEquals(setOf(27.5, 34.5), RungLogic.stack(MATRIX_STACK_KG, before, listOf(27.5), removed).own)
        // Lifted again: it's back for good.
        val again = before + ExerciseSetRow(WorkoutSet(id = 9, weightKg = 27.5, reps = 8, completedAt = 101), epochDay = 9, workoutId = 2)
        assertEquals(setOf(27.5, 34.5), RungLogic.stack(MATRIX_STACK_KG, again, emptyList(), removed).own)
    }

    @Test
    fun removingAWeightNeverBringsBackAnOlderOne() {
        val removed = { kg: Double -> if (kg == 22.5) 100L else null }
        val r = RungLogic.stack(MATRIX_STACK_KG, logged(20.0, 20.5, 21.0, 21.5, 22.0, 22.5), emptyList(), removed)
        assertEquals(setOf(22.0, 21.5, 21.0), r.own)
    }

    @Test
    fun aRemovedWeightBelongsToItsExerciseAndSurvivesABackup() {
        val s = com.stoicstrides.exercitium.data.settings.AppSettings().withWeightRemoved(7, 27.5, 100L)
        assertEquals(100L, s.weightRemovedAt(7, 27.5))
        assertEquals(null, s.weightRemovedAt(8, 27.5))
        val copy = com.stoicstrides.exercitium.data.backup.BackupCodec.encode(com.stoicstrides.exercitium.data.backup.BackupFile(appVersion = "t", createdAtMillis = 1, settings = s))
        val back = com.stoicstrides.exercitium.data.backup.BackupCodec.decode(copy) as com.stoicstrides.exercitium.data.backup.DecodeResult.Ok
        assertEquals(100L, back.backup.settings.weightRemovedAt(7, 27.5))
        assertEquals(null, s.withWeightRemoved(7, 27.5, null).weightRemovedAt(7, 27.5))
    }

    @Test
    fun aRingIsFullAtOneTurnAndLapsAfterThat() {
        assertEquals(Laps(0, 0f), Laps.of(0f))
        assertEquals(Laps(0, 0.5f), Laps.of(0.5f))
        assertEquals(Laps(0, 1f), Laps.of(1f))
        assertEquals(Laps(1, 0.5f), Laps.of(1.5f))
        assertEquals(Laps(1, 1f), Laps.of(2f))
        assertEquals(Laps(2, 0.25f), Laps.of(2.25f))
    }

    @Test
    fun dialHasEveryKilogramAndReachesPastHeavyWeights() {
        val r = RungLogic.dial(kg, logged(22.5), listOf(240.0))
        assertEquals(0.0, r.all.first(), 0.0)
        assertTrue(r.all.last() >= 260.0)
        assertEquals(22.5, r.all[r.indexOf(22.5)], 0.0)
        assertTrue(r.isOwn(r.indexOf(22.5)))
    }

    @Test
    fun poundsDialStopsEveryTwoAndAHalf() {
        val r = RungLogic.dial(GymWeightUnit.POUNDS, emptyList(), emptyList())
        assertEquals(2.5, Units.gymValue(r.all[1], GymWeightUnit.POUNDS), 1e-6)
        assertEquals(45.0, Units.gymValue(r.all[18], GymWeightUnit.POUNDS), 1e-6)
    }

    @Test
    fun withoutAStackTheStackChooserFallsBackToTheDial() {
        val r = RungLogic.forPicker(WeightPicker.STACK, emptyList(), kg, emptyList(), listOf(20.0))
        assertTrue(r.all.size > 100)
        assertEquals(MATRIX_STACK_KG, RungLogic.forPicker(WeightPicker.BUTTONS, MATRIX_STACK_KG, kg, emptyList(), listOf(34.0)).all)
    }

    private fun drop(set: WorkoutSet, type: ExerciseType = ExerciseType.WEIGHT_REPS, lower: Boolean = false) =
        PlateDrop.of(type, set, lower, MATRIX_STACK_KG, kg, DistanceUnit.KILOMETRES)

    @Test
    fun beatenPlatesFallLightestFirst() {
        val d = drop(WorkoutSet(weightKg = 39.0, reps = 10, durationSec = 42))
        assertEquals(listOf("14", "18", "23", "25", "27", "32", "37"), d.beaten)
        assertEquals("39 kg × 10", d.best)
    }

    @Test
    fun aBestPastTheStackCarriesOnInPlainSteps() {
        assertEquals(listOf("37", "39", "45", "52", "59", "60", "62.5"), drop(WorkoutSet(weightKg = 65.0, reps = 5)).beaten)
    }

    @Test
    fun lightestPlateAndOddTypesStillHaveSomethingToShow() {
        assertEquals(emptyList<String>(), drop(WorkoutSet(weightKg = 14.0, reps = 5)).beaten)
        assertEquals(listOf("59", "52", "45"), drop(WorkoutSet(weightKg = 39.0, reps = 8), lower = true).beaten)
        assertEquals(listOf("5", "6", "7", "8", "9", "10", "11"), drop(WorkoutSet(reps = 12), ExerciseType.REPS).beaten)
        assertEquals("1:05", drop(WorkoutSet(durationSec = 65), ExerciseType.TIME).best)
        assertTrue(drop(WorkoutSet(distanceM = 5000.0, durationSec = 1500), ExerciseType.DISTANCE_TIME).beaten.isNotEmpty())
        assertTrue(drop(WorkoutSet(weightKg = 0.0, reps = 0)).beaten.isEmpty())
    }

    @Test
    fun totalLiftedLeavesOutAssistanceAndUntickedSets() {
        val sets = listOf(
            WorkoutSet(id = 1, workoutExerciseId = 1, weightKg = 32.0, reps = 12, completedAt = 1),
            WorkoutSet(id = 2, workoutExerciseId = 1, weightKg = 39.0, reps = 10),
            WorkoutSet(id = 3, workoutExerciseId = 2, weightKg = 40.0, reps = 10, completedAt = 1),
            WorkoutSet(id = 4, workoutExerciseId = 3, reps = 20, completedAt = 1),
        )
        assertEquals(384.0, WorkoutLogic.volumeKg(sets, assisted = setOf(2L)), 0.0)
    }

    @Test
    fun effectsStartOnForAcademiaAndQuietForCandy() {
        val his = AppSettings()
        assertTrue(his.setFlareOn && his.restLightOn && his.platesLiftOn)
        assertEquals(VibrationLevel.HEAVY, his.vibrationLevel)
        assertEquals(CelebrationStyle.STACK_DROP, his.pbStyleNow())
        val hers = AppSettings(themeFamily = ThemeFamily.CANDY_PINK)
        assertFalse(hers.setFlareOn || hers.restLightOn || hers.platesLiftOn)
        assertEquals(VibrationLevel.FULL, hers.vibrationLevel)
        // Her celebrations carry on as before.
        assertEquals(CelebrationStyle.CONFETTI, hers.pbStyleNow())
        assertEquals(CelebrationStyle.HEART_BURST, hers.finishStyleNow())
        assertTrue(hers.copy(restLight = true).restLightOn)
    }

    @Test
    fun oneSwitchTurnsEverythingOffAndRemembersChoices() {
        val s = AppSettings(effects = false, restLight = true)
        assertFalse(s.setFlareOn || s.restLightOn || s.platesLiftOn)
        assertEquals(CelebrationStyle.OFF, s.pbStyleNow())
        assertEquals(CelebrationStyle.OFF, s.finishStyleNow())
        assertEquals(CelebrationStyle.STACK_DROP, s.copy(effects = true).pbStyleNow())
        assertTrue(s.copy(effects = true).restLightOn)
    }

    @Test
    fun vibrationPatternsNeverOverlapAndHeavyIsLongest() {
        val hits = listOf(Buzz.Hit(0f, 40), Buzz.Hit(0.02f, 40), Buzz.Hit(0.5f, 100, 0.5f))
        assertNull(Buzz.waveform(hits, VibrationLevel.OFF))
        val full = Buzz.waveform(hits, VibrationLevel.FULL)!!
        val heavy = Buzz.waveform(hits, VibrationLevel.HEAVY)!!
        assertEquals(full.first.size, full.second.size)
        assertEquals(6, full.first.size)
        assertTrue(full.first.all { it >= 0 })
        assertTrue(full.second.all { it in 0..255 })
        fun on(p: Pair<LongArray, IntArray>) = p.first.filterIndexed { i, _ -> i % 2 == 1 }.sum()
        assertTrue(on(heavy) > on(full))
        // The later hit still lands on time.
        assertEquals(500, full.first.take(5).sum())
    }

    @Test
    fun turningTheRingSetsTheTimeLeft() {
        val c = Countdown(CountdownKind.REST, "Rest", 90_000, endAt = 100_000)
        val shorter = TimerMath.withRemaining(c, 20_000, 50_000)
        assertEquals(70_000L, shorter.endAt)
        assertEquals(90_000L, shorter.totalMs)
        val longer = TimerMath.withRemaining(c, 150_000, 50_000)
        assertEquals(150_000L, longer.totalMs)
        val paused = TimerMath.withRemaining(TimerMath.pause(c, 50_000), 30_000, 60_000)
        assertNull(paused.endAt)
        assertEquals(30_000L, paused.remainingMs)
        assertNotNull(TimerMath.resume(paused, 70_000).endAt)
    }

    @Test
    fun restLightDrainsAndWakesAtTheEnd() {
        assertTrue(restAt(90f, 90f).front > restAt(45f, 90f).front)
        assertTrue(restAt(45f, 90f).front > restAt(2f, 90f).front)
        assertTrue(restAt(3f, 90f).power > restAt(3.6f, 90f).power)
        assertTrue(restAt(60f, 90f).power < 0.6f)
        assertEquals(0f, flareAt(1f).power, 0f)
    }
}
