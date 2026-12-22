package com.stoicstrides.exercitium

import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.stoicstrides.exercitium.data.db.Exercise
import com.stoicstrides.exercitium.data.db.ExerciseType
import com.stoicstrides.exercitium.data.db.MeasureKind
import com.stoicstrides.exercitium.data.db.WeightPicker
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.data.settings.DarkModePref
import com.stoicstrides.exercitium.data.settings.ThemeFamily
import java.io.File
import java.time.LocalDate
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Opens the real app and does a workout from start to finish, in both themes. With
 * -Pscreens=<folder> it also saves a picture of each step.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-420dpi")
class WalkthroughTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<ExercitiumApp>()
    private val gym get() = app.container.gym
    private var folder: File? = System.getProperty("screens")?.let(::File)
    private var shot = 0

    // ---------------------------------------------------------------- Helpers

    /** Lets both the app's real clock and its animation clock move on together. */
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
        shot++
        val dir = folder ?: return
        dir.mkdirs()
        val roots = rule.onAllNodes(isRoot())
        val count = roots.fetchSemanticsNodes().size
        val image = roots[count - 1].captureToImage().asAndroidBitmap()
        File(dir, "%02d-%s.png".format(shot, name)).outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun find(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        // Pages overlap for a moment while they change, so take the newest.
        repeat(120) {
            val n = rule.onAllNodes(matcher).fetchSemanticsNodes().size
            if (n > 0) return rule.onAllNodes(matcher)[n - 1]
            run(50)
        }
        throw AssertionError("Not on screen: ${matcher.description}")
    }

    /** Scrolls down by hand until it's comfortably on screen. (performScrollTo waits for ever on a paused clock.) */
    private fun reach(t: String): SemanticsNodeInteraction {
        repeat(12) {
            val nodes = rule.onAllNodes(hasText(t)).fetchSemanticsNodes()
            val root = rule.onAllNodes(isRoot())[0]
            val tall = root.fetchSemanticsNode().size.height
            if (nodes.isNotEmpty() && nodes.last().boundsInRoot.let { it.height > 0 && it.bottom < tall * 0.86f }) return rule.onAllNodes(hasText(t))[nodes.size - 1]
            root.performTouchInput { swipeUp(startY = height * 0.7f, endY = height * 0.4f, durationMillis = 300) }
            run(500)
        }
        throw AssertionError("Couldn't scroll to: $t")
    }

    private fun text(t: String, part: Boolean = false) = find(hasText(t, substring = part))
    private fun described(t: String) = find(hasContentDescription(t, substring = true))
    private fun gone(t: String) = rule.onAllNodes(hasText(t)).fetchSemanticsNodes().isEmpty()

    /** The timer ring: the one thing with this label on it. */
    private fun ring(label: String) = find(
        SemanticsMatcher("ring saying $label") { n ->
            val texts = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
            val said = n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            texts.any { it == label } || said.any { it.contains(label, ignoreCase = true) }
        },
    )

    private fun seed(settings: AppSettings): Long = runBlocking {
        app.container.settings.update { settings }
        val press = gym.createExercise(Exercise(name = "Chest press", type = ExerciseType.WEIGHT_REPS, notes = "Seat on 4", targetSecPerRep = 3.0))
        val row = gym.createExercise(Exercise(name = "Seated row", type = ExerciseType.WEIGHT_REPS, weightPicker = WeightPicker.DIAL))
        val plank = gym.createExercise(Exercise(name = "Plank", type = ExerciseType.TIME))
        val routine = gym.createRoutine("Push day")
        listOf(press, row, plank).forEach { gym.addToRoutine(routine, it) }
        // Five earlier sessions, getting heavier.
        val today = LocalDate.now().toEpochDay()
        listOf(18.0, 23.0, 21.5, 27.0, 32.0).forEachIndexed { i, kg ->
            val w = gym.backfillWorkout(routine, today - 24 + i * 5, 14.0)
            gym.dao.workoutExercises(w).forEach { e ->
                gym.dao.setsFor(e.id).forEach { s ->
                    gym.editSet(s.id) {
                        when (e.exerciseId) {
                            plank -> it.copy(durationSec = 40 + i * 5)
                            press -> it.copy(weightKg = kg, reps = 8, durationSec = 26)
                            else -> it.copy(weightKg = kg + 5, reps = 10)
                        }
                    }
                    gym.setDone(s.id, true)
                }
            }
            gym.finishWorkout(w)
        }
        gym.startWorkout(routine, 14.0)
    }

    /** Stops a walk that has got stuck, saying where, rather than holding up the whole build. */
    private fun watchdog(): Thread {
        val main = Thread.currentThread()
        return thread(isDaemon = true, name = "watchdog") {
            try {
                Thread.sleep(LIMIT_MS)
                val where = main.stackTrace
                System.err.println("WATCHDOG stuck at:\n" + where.take(60).joinToString("\n") { "WATCHDOG   $it" })
                Runtime.getRuntime().halt(9)
            } catch (_: InterruptedException) {
                // Finished in good time.
            }
        }
    }

    private fun open(settings: AppSettings, block: (Long) -> Unit) {
        val guard = watchdog()
        try {
            walk(settings, block)
        } finally {
            guard.interrupt()
        }
    }

    private fun walk(settings: AppSettings, block: (Long) -> Unit) {
        val workout = seed(settings)
        rule.mainClock.autoAdvance = false
        ActivityScenario.launch(MainActivity::class.java).use {
            run(1500)
            block(workout)
        }
    }

    // ---------------------------------------------------------------- The two walks

    @Test
    fun darkAcademiaWorkout() = open(AppSettings(themeFamily = ThemeFamily.DARK_ACADEMIA, darkMode = DarkModePref.DARK, countInSeconds = 1)) { id ->
        picture("today")
        text("Resume").performClick()
        run(900)
        picture("list")
        text("Chest press").performClick()
        run(250)
        picture("card-opening")
        run(900)
        picture("set-ready")
        val first = runBlocking { gym.dao.workoutExercises(id).first().let { e -> gym.dao.setsFor(e.id) } }

        // Heavier, one notch, by the button.
        val before = first[0].weightKg!!
        described("Heavier").performClick()
        run(500)
        assertTrue("the button makes it heavier", runBlocking { gym.dao.set(first[0].id) }!!.weightKg!! > before)
        picture("set-heavier")

        // Start, count in, lift, stop.
        ring("START").performClick()
        run(500)
        picture("get-ready")
        run(2400)
        picture("lifting")
        text("Cancel this set's timer")
        run(900)
        ring("STOP").performClick()
        run(900)
        text("How many reps?")
        picture("reps")
        text("Save set").performClick()
        run(260)
        picture("saved-flare")
        run(700)
        picture("stack-drop")
        run(900)
        picture("stack-drop-landed")
        run(4200)
        assertTrue(runBlocking { gym.dao.set(first[0].id) }!!.isDone)
        picture("rest")
        assertNotNull(app.container.timers.state.value.countdown)

        // On to the next exercise with a swipe.
        text("Skip").performClick()
        run(700)
        described("Exercise options").performClick()
        run(900)
        picture("options")
        text("Dial").performClick()
        run(500)
        picture("options-dial")
        assertEquals(WeightPicker.DIAL, runBlocking { gym.dao.exercise(gym.dao.workoutExercises(id).first().exerciseId) }!!.weightPicker)
        text("Effects and vibration").performClick()
        run(900)
        picture("effects")
    }

    @Test
    fun candyPinkWorkout() = open(AppSettings(themeFamily = ThemeFamily.CANDY_PINK, darkMode = DarkModePref.LIGHT, countInSeconds = 0)) { id ->
        picture("today")
        text("Resume").performClick()
        run(900)
        text("Seated row").performClick()
        run(1200)
        picture("dial")
        rule.onAllNodes(isRoot())[0].performTouchInput { swipeLeft(startX = right - 40f, endX = 40f, durationMillis = 180) }
        run(1200)
        picture("swiped-to-plank")
        text("Plank")
        ring("START").performClick()
        run(1500)
        picture("holding")
        text("Cancel this set's timer").performClick()
        run(800)
        assertNull("cancelling logs nothing", app.container.timers.state.value.stopwatch)
        assertTrue(runBlocking { gym.dao.workoutExercises(id).flatMap { gym.dao.setsFor(it.id) } }.none { it.isDone })
        picture("cancelled")
    }

    @Test
    fun restOfTheApp() = open(AppSettings(themeFamily = ThemeFamily.CANDY_PINK, darkMode = DarkModePref.DARK)) { _ ->
        text("Routines").performClick()
        run(1200)
        picture("routines")
        reach("Chest press").performClick()
        run(1800)
        picture("exercise-graph")
    }

    @Test
    fun bodyPage() {
        runBlocking {
            app.container.body.ensureBuiltIns()
            val weight = app.container.db.bodyDao().allMeasures().first { it.kind == MeasureKind.BODY_WEIGHT }
            val day = 86_400_000L
            listOf(82.4, 81.9, 82.1, 81.2).forEachIndexed { i, kg ->
                app.container.body.saveEntry(null, System.currentTimeMillis() - (28 - i * 7) * day, mapOf(weight.id to kg))
            }
        }
        open(AppSettings(darkMode = DarkModePref.LIGHT)) {
            text("Body").performClick()
            run(1200)
            picture("body")
            reach("Add reading").performClick()
            run(1200)
            picture("body-entry")
            described("Body weight dial").performTouchInput { swipeLeft(durationMillis = 120) }
            run(1500)
            picture("body-dial-moved")
            rule.onAllNodes(isRoot())[0].performTouchInput { swipeUp() }
        }
    }

    private companion object {
        const val LIMIT_MS = 180_000L
    }
}
