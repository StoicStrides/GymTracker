package com.stoicstrides.exercitium

import com.stoicstrides.exercitium.data.settings.ReadyTheme
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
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
import com.stoicstrides.exercitium.timers.TimerMath
import java.io.File
import java.time.LocalDate
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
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
open class WalkthroughTest {
    /** The same walks are taken again with liquid glass on: see [GlassWalkthroughTest]. */
    @org.junit.Before
    fun shadersForThisRenderer() = spellForTests()

    protected open val glass = false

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

    /** Moves only the animations on, for catching one at an exact moment. */
    private fun animate(ms: Long) {
        repeat((ms / 16).toInt()) {
            rule.mainClock.advanceTimeBy(16)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun picture(name: String) {
        shot++
        val dir = folder ?: return
        dir.mkdirs()
        // Each window on top of the last: the page, then any sheet over it. (captureToImage needs the clock running.)
        val windows = rule.onAllNodes(isRoot()).fetchSemanticsNodes().mapNotNull { (it.root as? ViewRootForTest)?.view?.rootView }.distinct()
        val image = Bitmap.createBitmap(windows[0].width, windows[0].height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        windows.forEach { w ->
            val part = Bitmap.createBitmap(w.width, w.height, Bitmap.Config.ARGB_8888)
            PixelCopy.request(PixelCopy.Request.Builder.ofWindow(w).setSourceRect(Rect(0, 0, w.width, w.height)).setDestinationBitmap(part).build(), { it.run() }) {}
            shadowOf(Looper.getMainLooper()).idle()
            // Sheets fill the width and rest on the bottom; dialogs sit in the middle.
            val full = w.width == image.width
            canvas.drawBitmap(part, (image.width - w.width) / 2f, (image.height - w.height) / if (full) 1f else 2f, null)
        }
        File(dir, (if (glass) "glass-" else "") + "%02d-%s.png".format(shot, name)).outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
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
        val workout = seed(settings.copy(glass = glass))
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
        animate(120)
        run(60)
        picture("saved-flare")
        animate(180)
        picture("saved-flare-2")
        run(300)
        animate(900)
        picture("stack-drop")
        repeat(4) {
            animate(350)
            picture("stack-drop-$it")
        }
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
    fun customWeightThenFinish() = open(AppSettings(themeFamily = ThemeFamily.DARK_ACADEMIA, darkMode = DarkModePref.LIGHT, countInSeconds = 0)) { id ->
        text("Resume").performClick()
        run(900)
        text("Chest press").performClick()
        run(1200)
        find(SemanticsMatcher("the number") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Type a value" }).performClick()
        run(700)
        find(hasSetTextAction()).performTextReplacement("34.5")
        run(200)
        picture("typing")
        text("Done").performClick()
        run(900)
        picture("custom-plate")
        val first = runBlocking { gym.dao.workoutExercises(id).first().let { e -> gym.dao.setsFor(e.id) } }.first()
        assertEquals(34.5, first.weightKg!!, 0.001)
        ring("START").performClick()
        run(3200)
        ring("STOP").performClick()
        run(900)
        text("Save set").performClick()
        run(7000)
        described("Workout options").performClick()
        run(500)
        text("Finish workout").performClick()
        run(900)
        picture("finish-question")
        text("Finish").performClick()
        run(200)
        repeat(6) {
            animate(700)
            picture("finish-$it")
        }
        run(4000)
        picture("after-finish")
        assertNotNull(runBlocking { gym.dao.workout(id) }!!.endedAt)
    }

    /** On a shorter screen, about what's left once the phone's own bars have had their share. */
    @Test
    @Config(qualifiers = "w384dp-h740dp-450dpi")
    fun restRingOverviewAndEffectsOff() = open(
        AppSettings(themeFamily = ThemeFamily.CANDY_PINK, darkMode = DarkModePref.LIGHT, countInSeconds = 0, effects = false, weightPicker = WeightPicker.STACK),
    ) { id ->
        text("Resume").performClick()
        run(900)
        text("Chest press").performClick()
        run(1200)
        picture("candy-stack")
        described("Heavier").performClick()
        run(400)
        ring("START").performClick()
        run(3200)
        ring("STOP").performClick()
        run(900)
        picture("candy-reps")
        text("Save set").performClick()
        run(1500)
        text("Set saved. Personal best: ", part = true)
        text("Undo")
        picture("effects-off-message")

        // Take hold of the rest and wind it back a third of a turn.
        val timers = app.container.timers
        val before = TimerMath.remainingMs(timers.state.value.countdown!!, System.currentTimeMillis())
        assertTrue("a rest is running: $before", before in 80_000..90_000)
        val time = find(hasText("1:2", substring = true)).fetchSemanticsNode().boundsInRoot
        val mid = Offset(time.center.x, time.center.y)
        val root = rule.onAllNodes(isRoot())[0]
        val radius = ringRadius(mid)
        fun at(turn: Double) = Offset(mid.x + (radius * sin(turn * 2 * PI)).toFloat(), mid.y - (radius * cos(turn * 2 * PI)).toFloat())
        // The whole circle is the usual 90 seconds.
        val from = before / 90_000.0
        root.performTouchInput { down(at(from)) }
        for (i in 1..20) {
            root.performTouchInput { moveTo(at(from - i / 20.0 * 2 / 3)) }
            run(16)
        }
        picture("winding")
        root.performTouchInput { up() }
        run(600)
        val after = TimerMath.remainingMs(timers.state.value.countdown!!, System.currentTimeMillis())
        assertTrue("wound back by about a minute, from $before to $after", before - after in 55_000..68_000)

        // The overview: swipe a set away, then bring it back.
        described("Overview of all sets").performClick()
        run(1500)
        picture("overview")
        fun count() = runBlocking { gym.dao.workoutExercises(id).sumOf { gym.dao.setsFor(it.id).size } }
        val had = count()
        val row = rule.onAllNodes(hasContentDescription("Set 2 options"))[0].fetchSemanticsNode().boundsInRoot
        root.performTouchInput { swipe(Offset(row.left - 40f, row.center.y), Offset(row.left - 620f, row.center.y), 220) }
        run(1200)
        picture("swiped-away")
        assertEquals(had - 1, count())
        text("Undo").performClick()
        run(1000)
        assertEquals("Undo brings it back", had, count())
        picture("undone")
        // A name in the overview opens that exercise.
        rule.onAllNodes(hasText("Chest press"))[0].performClick()
        run(1200)
        described("Exercise options")
        assertTrue(gone("Tick set"))
        picture("opened-from-overview")
    }

    /** The ring fills the space above the buttons, and its rim is about this far down to them. */
    private fun ringRadius(mid: Offset): Double = (text("Skip").fetchSemanticsNode().boundsInRoot.top - mid.y) * 0.85

    @Test
    fun settingsPage() = open(AppSettings(themeFamily = ThemeFamily.CANDY_PINK, darkMode = DarkModePref.LIGHT)) { _ ->
        described("Previous month").performClick()
        run(260)
        picture("month-sliding")
        run(900)
        picture("month-before")
        text("Settings").performClick()
        run(900)
        reach("Effects and vibration")
        picture("settings-effects")
        reach("Plates lift during a set")
        picture("settings-effects-2")
        reach("Celebrations")
        picture("settings-celebrations")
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
    fun abyssDark() = newTheme(ThemeFamily.ABYSS, DarkModePref.DARK)

    @Test
    fun abyssLight() = newTheme(ThemeFamily.ABYSS, DarkModePref.LIGHT)

    @Test
    fun ribbonLight() = newTheme(ThemeFamily.RIBBON, DarkModePref.LIGHT)

    @Test
    fun ribbonDark() = newTheme(ThemeFamily.RIBBON, DarkModePref.DARK)

    /** A set from start to rest in one of the newer themes, sliding the weight, saving, and winding the rest. */
    private fun newTheme(theme: ThemeFamily, mode: DarkModePref) = open(AppSettings(themeFamily = theme, darkMode = mode, countInSeconds = 0, weightPicker = WeightPicker.STACK)) { id ->
        val name = "${theme.name}-${mode.name}-".lowercase()
        picture(name + "today")
        text("Resume").performClick()
        run(900)
        text("Chest press").performClick()
        run(1500)
        picture(name + "ready")
        val first = runBlocking { gym.dao.workoutExercises(id).first().let { e -> gym.dao.setsFor(e.id) } }.first()
        // Sliding down the chooser still picks a heavier weight.
        described("Weight stack").performTouchInput {
            down(center)
            moveBy(Offset(0f, height * 0.18f))
            moveBy(Offset(0f, height * 0.12f))
            up()
        }
        run(900)
        val heavy = runBlocking { gym.dao.set(first.id) }!!.weightKg!!
        assertTrue("it slides to a heavier weight: $heavy", heavy > first.weightKg!!)
        picture(name + "heavier")
        ring("START").performClick()
        run(2600)
        picture(name + "lifting")
        ring("STOP").performClick()
        run(900)
        text("Save set").performClick()
        run(150)
        animate(500)
        picture(name + "best")
        animate(600)
        picture(name + "best-later")
        run(6500)
        picture(name + "rest")
        val left = TimerMath.remainingMs(app.container.timers.state.value.countdown!!, System.currentTimeMillis())
        text("−15 s").performClick()
        text("−15 s").performClick()
        text("−15 s").performClick()
        run(900)
        assertTrue(TimerMath.remainingMs(app.container.timers.state.value.countdown!!, System.currentTimeMillis()) < left - 40_000)
        picture(name + "rest-later")
        text("Skip").performClick()
        run(900)
        ring("START")
    }

    /** Every colour's own name, the code that was typed still there afterwards, and a new name for the theme. */
    @Test
    fun coloursKeepWhatWasPicked() = open(AppSettings(themeFamily = ThemeFamily.CANDY_PINK, darkMode = DarkModePref.DARK)) { _ ->
        text("Settings").performClick()
        run(900)
        text("Change").performClick()
        run(900)
        assertTrue("no false alarm", gone("Hard to read"))
        text("Rename").performClick()
        run(600)
        picture("rename")
        text("Save").performClick()
        run(700)
        // Typing a name is tried on real Android (stress/looks.py): this renderer never finishes laying out the box once it's typed in.
        runBlocking { app.container.settings.update { it.withThemeName("Bubblegum") } }
        run(700)
        text("Bubblegum · dark")
        text("Was Candy pink")
        picture("renamed")
        for ((label, hex) in listOf("Panels" to "#1B100E", "Quiet text" to "#D2A898", "Icons" to "#FF9440", "Text on accent" to "#1F0500")) {
            reach(label).performClick()
            run(600)
            assertTrue("$label is what the box says", gone("Accent colour"))
            find(hasSetTextAction()).performTextReplacement(hex)
            run(200)
            if (label == "Icons") picture("colour-box")
            text("Use this").performClick()
            run(700)
            reach("$label •")
            text(hex)
            // Opened and saved again, it doesn't drift.
            reach("$label •").performClick()
            run(600)
            text("Use this").performClick()
            run(700)
            text(hex)
            assertEquals(hex, app.container.settings.let { runBlocking { it.current() } }.colorOverrides["CANDY_PINK.DARK." + when (label) { "Icons" -> "ICON"; "Quiet text" -> "TEXT_MUTED"; "Panels" -> "SURFACE"; else -> "ON_ACCENT" }])
        }
        picture("colours")
        described("Back").performClick()
        run(900)
        text("Bubblegum")
        assertTrue(gone("Candy pink"))
        picture("picker")
        // A ready-made theme is one tap, and stays when you come back.
        reach("Northern lights").performClick()
        run(700)
        text("Northern lights is always dark.")
        picture("northern-picker")
        reach("Sorbet").performClick()
        run(700)
        text("Sorbet is always light.")
        assertEquals(ReadyTheme.SORBET, runBlocking { app.container.settings.current() }.ready)
        reach("Dark academia").performClick()
        run(500)
        assertEquals(null, runBlocking { app.container.settings.current() }.ready)
    }

    /** Every ready-made theme through a set and its rest. */
    @Test
    fun readyThemes() {
        for (theme in ReadyTheme.entries) open(AppSettings(countInSeconds = 0, weightPicker = WeightPicker.STACK).wearing(theme)) { _ ->
            val k = theme.name.lowercase().replace('_', '-')
            picture("ready-$k-today")
            text("Resume").performClick()
            run(900)
            text("Chest press").performClick()
            run(1500)
            picture("ready-$k-set")
        }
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

/** Everything still works, and can be found, when it's made of glass. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-420dpi")
class GlassWalkthroughTest : WalkthroughTest() {
    override val glass = true

    @org.junit.Before
    fun olderSpelling() {
        spellForTests()
        assertTrue("the glass can be drawn here", com.stoicstrides.exercitium.ui.glass.glassPossible)
    }
}

/** What phones write as `picture.eval(place)`, the tests' older graphics library calls `sample(picture, place)`. */
internal fun spellForTests() {
    com.stoicstrides.exercitium.ui.glass.spelling = { it.replace(Regex("(sharp|soft)\\.eval\\("), "sample($1, ") }
}
