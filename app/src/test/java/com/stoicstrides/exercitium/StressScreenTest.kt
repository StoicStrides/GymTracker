package com.stoicstrides.exercitium

import android.app.NotificationManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.stoicstrides.exercitium.data.db.Exercise
import com.stoicstrides.exercitium.data.db.ExerciseType
import com.stoicstrides.exercitium.data.db.MeasureKind
import com.stoicstrides.exercitium.data.db.Workout
import com.stoicstrides.exercitium.data.db.WorkoutExercise
import com.stoicstrides.exercitium.data.db.WorkoutSet
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.data.settings.DarkModePref
import com.stoicstrides.exercitium.timers.CountdownKind
import com.stoicstrides.exercitium.timers.TimerMath
import com.stoicstrides.exercitium.ui.components.ScreenAwake
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TimeZone
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Uses the real screens the way a hurried, confused or unlucky person would. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-420dpi")
class StressScreenTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<ExercitiumApp>()
    private val gym get() = app.container.gym
    private val timers get() = app.container.timers
    private val folder: File? = System.getProperty("screens")?.let(::File)
    private val zone = TimeZone.getDefault()
    private val plain = AppSettings(darkMode = DarkModePref.LIGHT, effects = false)

    @After
    fun tidy() = TimeZone.setDefault(zone)

    // ---------------------------------------------------------------- Helpers

    private fun run(ms: Long) {
        val until = System.currentTimeMillis() + ms
        var spent = 0L
        while (spent < ms || System.currentTimeMillis() < until) {
            shadowOf(Looper.getMainLooper()).idle()
            rule.mainClock.advanceTimeBy(16)
            spent += 16
            Thread.sleep(if (System.currentTimeMillis() < until) 6 else 0)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun picture(name: String) {
        val dir = folder ?: return
        dir.mkdirs()
        val windows = rule.onAllNodes(isRoot()).fetchSemanticsNodes().mapNotNull { (it.root as? ViewRootForTest)?.view?.rootView }.distinct()
        val image = Bitmap.createBitmap(windows[0].width, windows[0].height, Bitmap.Config.ARGB_8888)
        windows.filter { it.width == image.width }.forEach { w ->
            val part = Bitmap.createBitmap(w.width, w.height, Bitmap.Config.ARGB_8888)
            PixelCopy.request(PixelCopy.Request.Builder.ofWindow(w).setSourceRect(Rect(0, 0, w.width, w.height)).setDestinationBitmap(part).build(), { it.run() }) {}
            shadowOf(Looper.getMainLooper()).idle()
            Canvas(image).drawBitmap(part, 0f, (image.height - w.height).toFloat(), null)
        }
        File(dir, "stress-$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun find(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        repeat(80) {
            val n = rule.onAllNodes(matcher).fetchSemanticsNodes().size
            if (n > 0) return rule.onAllNodes(matcher)[n - 1]
            run(50)
        }
        throw AssertionError("Not on screen: ${matcher.description}. Showing: ${words()}")
    }

    private fun text(t: String, part: Boolean = false) = find(hasText(t, substring = part))
    private fun described(t: String) = find(hasContentDescription(t, substring = true))
    private fun nodes() = rule.onAllNodes(SemanticsMatcher("any") { true }).fetchSemanticsNodes()
    private fun words() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }.distinct().joinToString(" | ")
    private fun ring(label: String) = find(
        SemanticsMatcher("ring saying $label") { n ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label } ||
                n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it.contains(label, ignoreCase = true) }
        },
    )

    /** Two taps on the same spot, [gap] ms apart, wherever the screen has got to by then. */
    private fun doubleTap(node: SemanticsNodeInteraction, gap: Long = 120, across: Float = 0.5f) {
        val b = node.fetchSemanticsNode().boundsInRoot
        val at = Offset(b.left + b.width * across, b.center.y)
        val root = rule.onAllNodes(isRoot())[0]
        repeat(2) { i ->
            root.performTouchInput { down(at) }
            run(32)
            root.performTouchInput { up() }
            if (i == 0) run(gap)
        }
        run(900)
    }

    private fun seed(settings: AppSettings, daysAgo: Int = 0, planks: Boolean = false): Long = runBlocking {
        app.container.settings.update { settings }
        val press = gym.createExercise(Exercise(name = "Chest press", type = ExerciseType.WEIGHT_REPS))
        val plank = gym.createExercise(Exercise(name = "Plank", type = ExerciseType.TIME))
        val routine = gym.createRoutine("Push day")
        (if (planks) listOf(plank) else listOf(press, plank)).forEach { gym.addToRoutine(routine, it) }
        val id = gym.startWorkout(routine, 14.0)
        if (daysAgo > 0) {
            val w = gym.dao.workout(id)!!
            gym.dao.updateWorkout(w.copy(epochDay = w.epochDay - daysAgo, startedAt = w.startedAt - daysAgo * 86_400_000L))
        }
        id
    }

    private fun launch(block: (ActivityScenario<MainActivity>) -> Unit) {
        val main = Thread.currentThread()
        val guard = thread(isDaemon = true) {
            try {
                Thread.sleep(150_000)
                System.err.println("WATCHDOG " + main.stackTrace.take(40).joinToString("\nWATCHDOG "))
                Runtime.getRuntime().halt(9)
            } catch (_: InterruptedException) {
            }
        }
        rule.mainClock.autoAdvance = false
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                run(1200)
                block(it)
            }
        } finally {
            guard.interrupt()
        }
    }

    private fun openSet(name: String) {
        text("Resume").performClick()
        run(900)
        text(name).performClick()
        run(1200)
    }

    /** On screen, big enough to hit, and not underneath anything's edge. */
    private fun slideUp() {
        rule.onAllNodes(isRoot())[0].performTouchInput { swipeUp(startY = height * 0.9f, endY = height * 0.1f, durationMillis = 300) }
        run(900)
    }

    // ---------------------------------------------------------------- Tweaks for 0.9.2

    private fun sets(workout: Long) = runBlocking { gym.dao.workoutExercises(workout).first().let { gym.dao.setsFor(it.id) } }

    /** Two finished sets a week ago, 32 kg then 27.5 kg, and today's workout open on them. */
    private fun withLastWeek(settings: AppSettings): Long {
        val old = seed(settings, daysAgo = 7)
        runBlocking {
            val s = sets(old)
            listOf(32.0, 27.5).forEachIndexed { i, kg ->
                gym.editSet(s[i].id) { it.copy(weightKg = kg, reps = 10 - i, durationSec = 40) }
                gym.setDone(s[i].id, true)
            }
            gym.finishWorkout(old)
        }
        return runBlocking { gym.startWorkout(gym.dao.workout(old)!!.routineId, 14.0) }
    }

    @Test
    fun beforeTheFirstSetItShowsLastTimesFirst() {
        val id = withLastWeek(plain)
        launch {
            openSet("Chest press")
            text("First set last time")
            assertTrue(words(), "Last time 32 kg" in words())
            // Once there's a set today, that's the one to compare with.
            runBlocking {
                gym.editSet(sets(id)[0].id) { it.copy(weightKg = 37.0, reps = 9) }
                gym.setDone(sets(id)[0].id, true)
            }
            run(1500)
            text("Previous set")
            assertTrue(words(), "Last set 37 kg" in words())
        }
    }

    private fun removed(workout: Long) = runBlocking {
        app.container.settings.current().weightRemovedAt(gym.dao.workoutExercises(workout).first().exerciseId, 27.5) != null
    }

    @Test
    fun anAddedWeightCanBeRemovedAndPutBack() {
        val id = withLastWeek(plain)
        // The second set starts from last time's 27.5 kg.
        assertEquals(27.5, sets(id)[1].weightKg!!, 0.001)
        launch {
            openSet("Chest press")
            described("Exercise options").performClick()
            run(900)
            picture("remove-weight")
            described("Remove 27.5 kg").performClick()
            run(1200)
            picture("weight-removed")
            assertEquals("the first set is left alone", 32.0, sets(id)[0].weightKg!!, 0.001)
            assertEquals("the second moves to the nearest", 27.0, sets(id)[1].weightKg!!, 0.001)
            assertTrue(removed(id))
            text("Undo").performClick()
            run(900)
            assertEquals(27.5, sets(id)[1].weightKg!!, 0.001)
            assertTrue(!removed(id))
            described("Exercise options").performClick()
            run(900)
            described("Remove 27.5 kg").performClick()
            run(1200)
            described("Exercise options").performClick()
            run(900)
            assertTrue(words(), "Added weights" !in words())
            // Nothing already lifted changes.
            val history = runBlocking { gym.dao.exerciseHistory(gym.dao.workoutExercises(id).first().exerciseId) }
            assertTrue(history.any { it.set.weightKg == 27.5 })
        }
    }

    @Test
    fun aRestFillsTheRingAndCanBeTurnedPastFull() {
        val id = seed(plain.copy(restSeconds = 90))
        launch {
            openSet("Chest press")
            timers.startRest(90, id, sets(id)[0].id)
            run(1500)
            picture("ring-full")
            val b = text("REST").fetchSemanticsNode().boundsInRoot
            val root = rule.onAllNodes(isRoot())[0]
            val mid = b.center
            // The tappable middle is 74% of the ring; the rim is just outside it.
            val r = b.width / 2 / 0.74f * 0.93f
            fun at(turn: Double) = Offset((mid.x + r * kotlin.math.sin(turn * 2 * Math.PI)).toFloat(), (mid.y - r * kotlin.math.cos(turn * 2 * Math.PI)).toFloat())
            fun drag(from: Double, to: Double) {
                root.performTouchInput { down(at(from)) }
                run(50)
                for (i in 1..30) {
                    root.performTouchInput { moveTo(at(from + (to - from) * i / 30)) }
                    run(16)
                }
                picture("ring-turned-${(to * 100).toInt()}")
                root.performTouchInput { up() }
                run(700)
            }
            drag(0.0, 0.5)
            val left = TimerMath.remainingMs(timers.state.value.countdown!!, System.currentTimeMillis()) / 1000
            assertTrue("half a turn past full should be about 130 s, not $left", left in 124..136)
            drag(0.5, 1.75)
            val most = TimerMath.remainingMs(timers.state.value.countdown!!, System.currentTimeMillis()) / 1000
            assertTrue("and on round again: about 240 s, not $most", most in 232..248)
            drag(0.75, -1.5)
            val less = TimerMath.remainingMs(timers.state.value.countdown!!, System.currentTimeMillis()) / 1000
            assertTrue("and back again: about 38 s, not $less", less in 30..46)
        }
    }

    @Test
    fun theAppStaysUpright() {
        val info = app.packageManager.getActivityInfo(android.content.ComponentName(app, MainActivity::class.java), 0)
        assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, info.screenOrientation)
    }

    private fun assertReachable(what: String, node: SemanticsNodeInteraction, atLeast: Int = 36) {
        val n = node.fetchSemanticsNode()
        val root = rule.onAllNodes(isRoot())[0].fetchSemanticsNode().size
        val b = n.boundsInRoot
        val d = app.resources.displayMetrics.density
        assertTrue("$what can't be reached: it's ${(b.width / d).toInt()} by ${(b.height / d).toInt()} dp at $b on a ${root.width} by ${root.height} screen", b.height / d >= atLeast && b.width / d >= atLeast && b.bottom <= root.height + 1 && b.top >= 0)
    }

    // ---------------------------------------------------------------- Turning the phone and large text

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-420dpi")
    fun aSetCanBeStartedWithThePhoneOnItsSide() {
        seed(plain.copy(countInSeconds = 0))
        launch {
            openSet("Chest press")
            picture("sideways-start")
            slideUp()
            picture("sideways-start-2")
            assertReachable("START", ring("START"), atLeast = 150)
        }
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-420dpi")
    fun aSetCanBeSavedWithThePhoneOnItsSide() {
        val w = seed(plain.copy(countInSeconds = 0))
        launch {
            openSet("Chest press")
            val set = runBlocking { gym.dao.workoutSets(w).first().id }
            timers.startStopwatch(set, w)
            run(1500)
            runBlocking { timers.stopSetFromNotification() }
            run(900)
            slideUp()
            picture("sideways-save")
            assertReachable("Save set", text("Save set"), atLeast = 48)
        }
    }

    @Test
    @Config(qualifiers = "w384dp-h740dp-450dpi")
    fun theSetScreenWorksWithTheLargestText() {
        RuntimeEnvironment.setFontScale(2f)
        val w = seed(plain.copy(countInSeconds = 0))
        launch {
            openSet("Chest press")
            picture("large-start")
            assertReachable("START", ring("START"))
            val set = runBlocking { gym.dao.workoutSets(w).first().id }
            timers.startStopwatch(set, w)
            run(1500)
            runBlocking { timers.stopSetFromNotification() }
            run(900)
            picture("large-save")
            assertReachable("Save set", text("Save set"))
        }
    }

    @Test
    fun turningThePhoneKeepsAHalfTypedReading() {
        runBlocking { app.container.settings.update { plain } }
        launch { s ->
            text("Body").performClick()
            run(1200)
            scrollTo("Add reading").performClick()
            run(1200)
            val boxes = rule.onAllNodes(hasSetTextAction())
            boxes[0].performTextReplacement("11")
            boxes[2].performTextReplacement("46")
            run(200)
            s.recreate()
            run(1500)
            val typed = rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty() }
            assertTrue("after turning the phone the boxes hold $typed", typed.contains("11") && typed.contains("46"))
        }
    }

    private fun scrollTo(t: String): SemanticsNodeInteraction {
        repeat(14) {
            val found = rule.onAllNodes(hasText(t)).fetchSemanticsNodes()
            val root = rule.onAllNodes(isRoot())[0]
            val tall = root.fetchSemanticsNode().size.height
            if (found.isNotEmpty() && found.last().boundsInRoot.let { it.height > 0 && it.bottom < tall * 0.86f }) return rule.onAllNodes(hasText(t))[found.size - 1]
            root.performTouchInput { swipeUp(startY = height * 0.7f, endY = height * 0.45f, durationMillis = 300) }
            run(500)
        }
        throw AssertionError("Couldn't scroll to $t. Showing: ${words()}")
    }

    // ---------------------------------------------------------------- Double taps

    /** Real double taps are anywhere from about 40 to 300 ms apart. */
    private val gaps = listOf(16L, 40L, 80L, 150L, 220L, 300L)

    @Test
    fun doubleTappingNewRoutineMakesOneAndDoesNotCrash() {
        runBlocking { app.container.settings.update { plain } }
        val made = mutableListOf<String>()
        launch {
            gaps.forEach { gap ->
                val before = runBlocking { gym.dao.allRoutines().size }
                text("Start workout").performClick()
                run(900)
                doubleTap(text("New routine"), gap)
                made += "$gap ms: ${runBlocking { gym.dao.allRoutines().size } - before}"
                repeat(4) { if (!words().contains("Start workout | ")) { rule.onAllNodes(hasContentDescription("Back")).fetchSemanticsNodes().size.let { n -> if (n > 0) rule.onAllNodes(hasContentDescription("Back"))[n - 1].performClick() }; run(700) } }
            }
        }
        println("STRESS double New routine from Start: $made")
        assertTrue("routines made: $made", made.all { it.endsWith(": 1") })
    }

    @Test
    fun doubleTappingNewRoutineOnTheRoutinesTabMakesOne() {
        runBlocking { app.container.settings.update { plain } }
        val made = mutableListOf<String>()
        launch {
            gaps.take(4).forEach { gap ->
                val before = runBlocking { gym.dao.allRoutines().size }
                text("Routines").performClick()
                run(900)
                doubleTap(text("New routine").takeIf { it.fetchSemanticsNode().config.getOrNull(SemanticsActions.OnClick) != null } ?: find(SemanticsMatcher("button") { n -> n.config.getOrNull(SemanticsActions.OnClick) != null && n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "New routine" } }), gap)
                made += "$gap ms: ${runBlocking { gym.dao.allRoutines().size } - before}"
                repeat(3) { rule.onAllNodes(hasContentDescription("Back")).fetchSemanticsNodes().size.let { n -> if (n > 0) { rule.onAllNodes(hasContentDescription("Back"))[n - 1].performClick(); run(700) } } }
            }
        }
        println("STRESS double New routine on Routines: $made")
        assertTrue("routines made: $made", made.all { it.endsWith(": 1") })
    }

    @Test
    fun doubleTappingSaveKeepsOneReading() {
        runBlocking { app.container.settings.update { plain } }
        val made = mutableListOf<String>()
        launch {
            text("Body").performClick()
            run(1200)
            gaps.forEach { gap ->
                val before = runBlocking { app.container.body.dao.allEntries().size }
                rule.onAllNodes(hasText("Body")).fetchSemanticsNodes().maxBy { it.boundsInRoot.top }.let { n -> rule.onAllNodes(isRoot())[0].performTouchInput { down(n.boundsInRoot.center); up() } }
                run(900)
                scrollTo("Add reading").performClick()
                run(1200)
                rule.onAllNodes(hasSetTextAction())[0].performTextReplacement("11")
                run(200)
                doubleTap(text("Save"), gap)
                made += "$gap ms: ${runBlocking { app.container.body.dao.allEntries().size } - before}"
                rule.onAllNodes(isRoot())[0].performTouchInput { swipeDown(startY = height * 0.2f, endY = height * 0.8f, durationMillis = 200) }
                run(600)
            }
        }
        println("STRESS double Save reading: $made")
        assertTrue("readings saved: $made", made.all { it.endsWith(": 1") })
    }

    @Test
    fun doubleTappingDiscardOrFinishIsSafe() {
        val w = seed(plain)
        launch {
            openSet("Chest press")
            runBlocking { gym.setDone(gym.dao.workoutSets(w).first().id, true) }
            run(400)
            described("Workout options").performClick()
            run(400)
            text("Finish workout").performClick()
            run(500)
            // The question is a window of its own, so tap there first, then whatever is underneath.
            val b = text("Finish")
            val screen = rule.onAllNodes(isRoot())[0]
            b.performClick()
            run(40)
            screen.performTouchInput { down(Offset(width * 0.8f, height * 0.6f)); up() }
            run(1500)
            println("STRESS double Finish: ${words().take(300)}")
            assertTrue(runBlocking { gym.dao.workout(w)!!.endedAt } != null)
            assertEquals(1, runBlocking { gym.dao.workoutSets(w).size })
        }
    }

    @Test
    fun doubleTappingStartDoesNotLogAnEmptyHold() {
        val w = seed(plain.copy(countInSeconds = 0), planks = true)
        launch {
            openSet("Plank")
            doubleTap(ring("START"))
            run(600)
            val done = runBlocking { gym.dao.workoutSets(w).filter { it.isDone } }
            picture("double-start")
            assertTrue("logged as done: ${done.map { "${it.durationSec} s" }}", done.isEmpty())
        }
    }

    @Test
    fun doubleTappingSaveSetLeavesTheRestAlone() {
        val w = seed(plain.copy(countInSeconds = 0))
        launch {
            openSet("Chest press")
            val set = runBlocking { gym.dao.workoutSets(w).first().id }
            val report = mutableListOf<String>()
            listOf(0.15f to "left", 0.5f to "middle", 0.85f to "right").forEachIndexed { i, (across, name) ->
                val next = runBlocking { gym.dao.workoutSets(w)[i].id }
                timers.startStopwatch(next, w)
                run(300)
                runBlocking { timers.stopSetFromNotification() }
                run(900)
                if (i < 2) {
                    doubleTap(text("Save set"), across = across)
                    val c = timers.state.value.countdown
                    report += "$name: " + (c?.let { "${it.totalMs / 1000} s" } ?: "no rest")
                    timers.stopCountdown()
                    run(400)
                }
            }
            println("STRESS double Save set: $report, first=$set")
            assertTrue("the rest should be 90 s: $report", report.all { it.endsWith("90 s") })
        }
    }

    // ---------------------------------------------------------------- Coming back later

    @Test
    fun aWorkoutLeftOpenForDaysSaysSo() {
        val id = seed(plain, daysAgo = 2)
        launch {
            val card = words()
            picture("left-open")
            text("Resume").performClick()
            run(900)
            val page = words()
            println("STRESS left open. Today: $card. Workout: $page")
            val day = LocalDate.now().minusDays(2)
            fun says(s: String) = listOf("day", "ago", day.format(DateTimeFormatter.ofPattern("EEEE", Locale.UK)), day.format(DateTimeFormatter.ofPattern("d MMM", Locale.UK))).any { s.substringAfter("Workout in progress").substringBefore("Resume").contains(it) && it != "day" }
            assertTrue("the card only says: ${card.substringAfter("Workout in progress").substringBefore("Resume")}", says(card))
        }
        assertTrue(id > 0)
    }

    @Test
    fun setsLoggedTodayInAnOldWorkoutAreNotFiledUnderTheOldDay() {
        val id = seed(plain, daysAgo = 2)
        launch {
            openSet("Chest press")
            val today = LocalDate.now().toEpochDay()
            val set = runBlocking { gym.dao.workoutSets(id).first().id }
            runBlocking { gym.setDone(set, true); gym.finishWorkout(id) }
            val filed = runBlocking { gym.dao.workout(id)!!.epochDay }
            assertEquals("days out", 0L, today - filed)
        }
    }

    /** Two sets ticked two days ago, then forgotten. */
    private fun forgotten(): Long {
        val id = seed(plain, daysAgo = 2)
        runBlocking {
            gym.dao.workoutSets(id).take(2).forEach { s ->
                gym.setDone(s.id, true)
                gym.editSet(s.id) { it.copy(completedAt = System.currentTimeMillis() - 2 * 86_400_000L + 600_000) }
            }
        }
        return id
    }

    @Test
    fun anOldWorkoutCanBeFinishedAndAFreshOneStarted() {
        val id = forgotten()
        launch {
            text("Resume").performClick()
            run(900)
            text("Still open from ", part = true)
            picture("left-open-question")
            text("Finish it and start fresh").performClick()
            run(1500)
            val (old, new) = runBlocking { gym.dao.workout(id)!! to gym.dao.activeWorkout()!! }
            val today = LocalDate.now().toEpochDay()
            assertEquals(today - 2, old.epochDay)
            assertTrue("it ended when its last set was done, not now", old.endedAt!! < System.currentTimeMillis() - 86_400_000)
            assertEquals(2, runBlocking { gym.dao.workoutSets(id).size })
            assertEquals(today, new.epochDay)
            assertEquals("Push day", new.routineName)
            text("Which exercise first?")
            assertTrue(!words().contains("Still open from"))
        }
    }

    @Test
    fun anOldWorkoutCanJustBeFinished() {
        val id = forgotten()
        launch {
            text("Resume").performClick()
            run(900)
            text("Just finish it").performClick()
            run(1200)
            assertTrue(runBlocking { gym.dao.workout(id)!!.endedAt } != null)
            text("Start workout")
        }
    }

    @Test
    fun anOldWorkoutCanBeCarriedOnWithoutBeingAskedTwice() {
        val id = forgotten()
        launch {
            text("Resume").performClick()
            run(900)
            text("Carry on with it").performClick()
            run(900)
            described("Back").performClick()
            run(900)
            text("Resume").performClick()
            run(1200)
            assertTrue(!words().contains("Still open from"))
            assertTrue(runBlocking { gym.dao.workout(id)!!.endedAt } == null)
        }
    }

    @Test
    fun aWorkoutPageLeftOpenOvernightAsksTheNextDay() {
        val id = seed(plain)
        launch { s ->
            text("Resume").performClick()
            run(900)
            s.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            // The next evening, as far as the workout is concerned.
            runBlocking {
                val w = gym.dao.workout(id)!!
                gym.dao.updateWorkout(w.copy(epochDay = w.epochDay - 1, startedAt = w.startedAt - 90_000_000))
                val set = gym.dao.workoutSets(id).first().id
                gym.setDone(set, true)
                gym.editSet(set) { it.copy(completedAt = System.currentTimeMillis() - 86_400_000) }
            }
            run(600)
            s.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            run(1200)
            text("Still open from ", part = true)
        }
    }

    @Test
    fun todayIsTodayWhenTheAppHasBeenOpenOvernight() {
        TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Pago_Pago")) // UTC-11
        runBlocking { app.container.settings.update { plain } }
        val shown = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK)
        launch { s ->
            text(LocalDate.now().format(shown))
            s.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati")) // UTC+14: at least a day later
            s.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            run(1200)
            val real = LocalDate.now(ZoneId.of("Pacific/Kiritimati")).format(shown)
            assertTrue("it's $real, but the page says: ${words().take(60)}", words().contains(real))
        }
    }

    private fun keepsScreenOn(): Boolean {
        fun any(v: android.view.View): Boolean = v.keepScreenOn || (v is android.view.ViewGroup && (0 until v.childCount).any { any(v.getChildAt(it)) })
        return rule.onAllNodes(isRoot()).fetchSemanticsNodes().mapNotNull { (it.root as? ViewRootForTest)?.view?.rootView }.any { any(it) }
    }

    @Test
    fun aForgottenWorkoutLetsTheScreenSleep() {
        ScreenAwake.idleMs = 3_000 // ten minutes, on a phone
        val id = seed(plain)
        runBlocking {
            val set = gym.dao.workoutSets(id).first().id
            gym.setDone(set, true)
            gym.editSet(set) { it.copy(completedAt = System.currentTimeMillis() - 3 * 3_600_000) }
            gym.dao.workout(id)!!.let { gym.dao.updateWorkout(it.copy(startedAt = it.startedAt - 4 * 3_600_000)) }
        }
        launch {
            text("Resume").performClick()
            run(900)
            assertTrue("on while it's being used", keepsScreenOn())
            run(3_500)
            assertTrue("nothing done, no timer running, and the screen is still being kept on", !keepsScreenOn())
            described("Heavier")
        }
        ScreenAwake.idleMs = 10 * 60_000L
    }

    @Test
    fun everyBodyReadingCanStillBeCorrected() {
        val oldest = System.currentTimeMillis() - 24L * 7 * 86_400_000
        runBlocking {
            app.container.settings.update { plain }
            app.container.body.ensureBuiltIns()
            val w = app.container.body.dao.allMeasures().first { it.kind == MeasureKind.BODY_WEIGHT }.id
            repeat(25) { app.container.body.saveEntry(null, oldest + it * 7L * 86_400_000, mapOf(w to 70.0 + it / 10.0)) }
        }
        val want = java.time.Instant.ofEpochMilli(oldest).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.UK))
        launch {
            text("Body").performClick()
            run(1500)
            scrollTo("Show more").performClick()
            run(600)
            val all = words() // the page isn't lazy, so everything on it is here
            assertTrue("weekly readings for six months: the first ($want) can't be opened, changed or deleted", all.contains(want))
        }
    }

    @Test
    fun aNewReadingStartsEmptyAfterTheLastOneWasSaved() {
        runBlocking { app.container.settings.update { plain } }
        launch {
            text("Body").performClick()
            run(1200)
            repeat(2) { round ->
                scrollTo("Add reading").performClick()
                run(1200)
                val typed = rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty() }
                assertTrue("round $round starts with $typed", typed.all { it.isEmpty() })
                rule.onAllNodes(hasSetTextAction())[0].performTextReplacement("11")
                run(200)
                if (round == 0) text("Save").performClick() else described("Back").performClick()
                run(1200)
            }
            assertEquals(1, runBlocking { app.container.body.dao.allEntries().size })
        }
    }

    @Test
    fun turningThePhoneMidSetKeepsTheTimer() {
        val w = seed(plain.copy(countInSeconds = 0))
        launch { s ->
            openSet("Chest press")
            ring("START").performClick()
            run(1200)
            val started = timers.state.value.stopwatch?.startedAt
            s.recreate()
            run(1200)
            ring("STOP")
            assertEquals(started, timers.state.value.stopwatch?.startedAt)
            assertTrue(w > 0)
        }
    }

    // ---------------------------------------------------------------- Notifications off

    @Test
    fun aWorkoutSaysWhenRestAlertsCannotReachYou() {
        shadowOf(app.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(false)
        seed(plain)
        launch {
            openSet("Chest press")
            timers.startRest(90, 1)
            run(600)
            assertTrue("nothing on the workout page mentions it: ${words()}", words().contains("otification", ignoreCase = true) || words().contains("alert", ignoreCase = true))
        }
    }

    // ---------------------------------------------------------------- Editing

    @Test
    fun editingOneReadingLeavesTheOthersExactlyAsTheyWere() {
        val (entry, weight) = runBlocking {
            app.container.settings.update { plain }
            app.container.body.ensureBuiltIns()
            val m = app.container.body.dao.allMeasures()
            val w = m.first { it.kind == MeasureKind.BODY_WEIGHT }.id
            val fat = m.first { it.code == "fat" }.id
            app.container.body.saveEntry(null, System.currentTimeMillis() - 86_400_000, mapOf(w to 71.25, fat to 20.0)) to w
        }
        launch {
            text("Body").performClick()
            run(1200)
            repeat(5) {
                rule.onAllNodes(isRoot())[0].performTouchInput { swipeUp(startY = height * 0.7f, endY = height * 0.3f, durationMillis = 300) }
                run(400)
            }
            described("ptions").performClick()
            run(500)
            text("Edit").performClick()
            run(1200)
            val fatBox = rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().indexOfFirst { it.config.getOrNull(SemanticsProperties.EditableText)?.text == "20" }
            rule.onAllNodes(hasSetTextAction())[fatBox].performTextReplacement("19")
            run(300)
            text("Save").performClick()
            run(1200)
            val now = runBlocking { app.container.body.dao.valuesFor(entry).first { it.measureId == weight }.value }
            assertEquals("kg, though only the fat reading was changed", 71.25, now, 0.0001)
        }
    }

    // ---------------------------------------------------------------- What the app says when things go wrong

    @Test
    fun afterStorageFillsUpTryAgainBringsThePageBack() {
        seed(plain)
        launch {
            com.stoicstrides.exercitium.data.StorageTrouble.report(java.io.IOException("write failed: ENOSPC (No space left on device)"))
            run(700)
            text("the phone's storage is full", part = true)
            picture("storage-full")
            text("Try again").performClick()
            run(2000)
            assertTrue(!words().contains("Couldn't save"))
            openSet("Chest press")
            ring("START")
        }
    }

    @Test
    fun aDamagedDatabaseIsMentionedOnceAndOffersTheLastBackup() {
        val file = File(app.cacheDir, "mine.json")
        seed(plain)
        runBlocking {
            app.container.backup.writeTo(android.net.Uri.fromFile(file)).getOrThrow()
            gym.dao.activeWorkout()!!.let { gym.deleteWorkout(it.id) }
        }
        File(app.filesDir, "database-was-damaged").writeText("1")
        com.stoicstrides.exercitium.data.db.KeepDamaged.load(app)
        launch {
            text("Your saved workouts couldn't be read")
            picture("damaged")
            text("Use that copy").performClick()
            run(900)
            text("It holds 1 workout", part = true)
            picture("restore-question")
            text("Restore").performClick()
            run(1500)
            text("Workout in progress")
            assertTrue(!File(app.filesDir, "database-was-damaged").exists())
        }
    }

    @Test
    fun theNotificationsNoteCanBeHidden() {
        shadowOf(app.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(false)
        seed(plain)
        launch {
            openSet("Chest press")
            picture("notifications-off")
            assertReachable("START", ring("START"))
            text("Hide").performClick()
            run(500)
            assertTrue(!words().contains("Notifications are off"))
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h420dp-420dpi")
    fun theRestCanBeUsedWithTwoAppsOnScreen() {
        seed(plain)
        launch {
            openSet("Chest press")
            timers.startRest(90, 1)
            run(700)
            slideUp()
            picture("split-rest")
            assertReachable("Skip", text("Skip"))
            assertReachable("+15 s", text("+15 s"))
            text("+15 s").performClick()
            run(300)
            assertEquals(105_000L, timers.state.value.countdown?.totalMs)
        }
    }

    @Test
    fun theRepsQuestionSurvivesARebuildAndCanBeDiscarded() {
        val w = seed(plain.copy(countInSeconds = 0))
        launch { s ->
            openSet("Chest press")
            val set = runBlocking { gym.dao.workoutSets(w).first().id }
            ring("START").performClick()
            run(1200)
            ring("STOP").performClick()
            run(900)
            s.recreate()
            run(1500)
            text("How many reps?")
            text("Discard this time").performClick()
            run(700)
            ring("START")
            assertEquals(null, timers.state.value.askSetId)
            assertTrue(runBlocking { !gym.dao.set(set)!!.isDone })
        }
    }

    // ---------------------------------------------------------------- Restored nonsense

    @Test
    fun aBackupWithImpossibleDatesDoesNotStopTheAppOpening() {
        runBlocking {
            app.container.settings.update { plain }
            app.container.backup.importData(
                com.stoicstrides.exercitium.data.backup.BackupData(
                    exercises = listOf(Exercise(id = 1, name = "x")),
                    workouts = listOf(Workout(id = 1, epochDay = Long.MAX_VALUE, startedAt = Long.MAX_VALUE, endedAt = 1), Workout(id = 2, startedAt = Long.MIN_VALUE)),
                    workoutExercises = listOf(WorkoutExercise(id = 1, workoutId = 2, exerciseId = 1)),
                    sets = listOf(WorkoutSet(id = 1, workoutExerciseId = 1, weightKg = -5.0, reps = -3)),
                ),
            )
        }
        launch {
            text("Resume").performClick()
            run(900)
            text("x").performClick()
            run(900)
            assertTrue(words().isNotEmpty())
        }
    }

    @Test
    fun aBackupWithNonsenseSettingsStillOpensEveryPage() {
        val nonsense = """{"app":"Exercitium","formatVersion":6,"settings":{"restSeconds":-5,"countInSeconds":-3,"stopOffsetSeconds":99999,
            "customTimers":[-1,0,2147483647],"accentHex":"not a colour","colorOverrides":{"DARK_ACADEMIA.LIGHT.TEXT":"#12","x":"y"},
            "weightStepsKg":[-5,0,1e300],"lastBackupAtMillis":9223372036854775807,"vibration":"EARTHQUAKE"},"data":{}}"""
        seed(plain)
        runBlocking {
            val read = com.stoicstrides.exercitium.data.backup.BackupCodec.decode(nonsense) as com.stoicstrides.exercitium.data.backup.DecodeResult.Ok
            val rows = app.container.backup.exportData()
            app.container.backup.restore(read.backup.copy(data = rows)).getOrThrow()
        }
        launch {
            listOf("Settings", "Body", "Routines", "Today").forEach { text(it).performClick(); run(900) }
            openSet("Chest press")
            ring("START").performClick()
            run(900)
            assertTrue(words().contains("Chest press"))
        }
    }

    // ---------------------------------------------------------------- Screen reader

    @Test
    fun everythingThatCanBeTappedHasAName() {
        seed(plain)
        val problems = sortedSetOf<String>()
        fun check(page: String) {
            val d = app.resources.displayMetrics.density
            fun all(n: SemanticsNode): String = (n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + listOfNotNull(n.config.getOrNull(SemanticsProperties.StateDescription), n.config.getOrNull(SemanticsActions.OnClick)?.label)).joinToString(" ")
            val tall = rule.onAllNodes(isRoot())[0].fetchSemanticsNode().size.height
            // Whole ones only: a row half scrolled off the page isn't a small button.
            nodes().filter { it.config.getOrNull(SemanticsActions.OnClick) != null && it.boundsInRoot.height >= it.size.height - 1 && it.boundsInRoot.top > 1 && it.boundsInRoot.bottom < tall - 1 }.forEach { n ->
                val name = all(n).trim()
                if (name.isEmpty()) problems += "$page: no name for a ${(n.size.width / d).toInt()} by ${(n.size.height / d).toInt()} dp button at ${n.boundsInRoot.center.let { "${(it.x / d).toInt()},${(it.y / d).toInt()}" }}"
                else if (n.touchBoundsInRoot.let { it.height / d < 40 || it.width / d < 40 }) problems += "$page: \"$name\" is only ${(n.touchBoundsInRoot.width / d).toInt()} by ${(n.touchBoundsInRoot.height / d).toInt()} dp"
            }
        }
        launch {
            check("Today")
            text("Routines").performClick(); run(900); check("Routines")
            text("Body").performClick(); run(900); check("Body")
            text("Settings").performClick(); run(900)
            repeat(9) {
                check("Settings")
                rule.onAllNodes(isRoot())[0].performTouchInput { swipeUp(startY = height * 0.75f, endY = height * 0.25f, durationMillis = 300) }
                run(500)
            }
            text("Today").performClick(); run(900)
            openSet("Chest press"); check("Set")
            timers.startRest(90, 1); run(500); check("Rest")
            described("Overview of all sets").performClick(); run(1200); check("Overview")
        }
        println("STRESS names: ${problems.joinToString("; ")}")
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun aPausedRestCanBeResumedInTheApp() {
        seed(plain)
        launch {
            openSet("Chest press")
            timers.startRest(90, 1)
            timers.toggleCountdownPause() // Pause on the notification
            run(900)
            assertEquals(CountdownKind.REST, timers.state.value.countdown?.kind)
            val left = TimerMath.remainingMs(timers.state.value.countdown!!, System.currentTimeMillis())
            assertTrue("$left", left > 80_000)
            assertTrue("no way to carry on with the rest: ${words()}", listOf("Resume", "Go", "Carry on").any { w -> nodes().any { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == w } } })
        }
    }
}
