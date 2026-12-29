package com.stoicstrides.exercitium.ui.screens

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.Canvas
import com.stoicstrides.exercitium.data.settings.ThemeFamily
import com.stoicstrides.exercitium.ui.scene.snow
import com.stoicstrides.exercitium.ui.scene.rememberSway
import com.stoicstrides.exercitium.ui.glass.fade
import com.stoicstrides.exercitium.ui.glass.LocalGlass
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stoicstrides.exercitium.ui.glass.Pane
import com.stoicstrides.exercitium.ui.glass.plate
import com.stoicstrides.exercitium.data.db.ExerciseStatus
import com.stoicstrides.exercitium.data.db.ExerciseType
import com.stoicstrides.exercitium.data.db.WeightPicker
import com.stoicstrides.exercitium.data.db.WorkoutExerciseRow
import com.stoicstrides.exercitium.data.db.WorkoutSet
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.domain.FocusStep
import com.stoicstrides.exercitium.domain.PbKind
import com.stoicstrides.exercitium.domain.PersonalBest
import com.stoicstrides.exercitium.domain.RungLogic
import com.stoicstrides.exercitium.domain.Rungs
import com.stoicstrides.exercitium.domain.SetField
import com.stoicstrides.exercitium.domain.SetInfo
import com.stoicstrides.exercitium.domain.WorkoutLogic
import com.stoicstrides.exercitium.domain.units.Units
import com.stoicstrides.exercitium.timers.CountdownKind
import com.stoicstrides.exercitium.timers.TimerMath
import com.stoicstrides.exercitium.ui.LocalSnacks
import com.stoicstrides.exercitium.ui.WorkoutUi
import com.stoicstrides.exercitium.ui.WorkoutViewModel
import com.stoicstrides.exercitium.ui.components.ButtonKind
import com.stoicstrides.exercitium.ui.components.Dial
import com.stoicstrides.exercitium.ui.components.ExButton
import com.stoicstrides.exercitium.ui.components.ExCard
import com.stoicstrides.exercitium.ui.components.IconButton
import com.stoicstrides.exercitium.ui.components.MutedText
import com.stoicstrides.exercitium.ui.components.RingRest
import com.stoicstrides.exercitium.ui.components.RollingNumber
import com.stoicstrides.exercitium.ui.components.StepButton
import com.stoicstrides.exercitium.ui.components.Switch
import com.stoicstrides.exercitium.ui.components.TimerRing
import com.stoicstrides.exercitium.ui.components.WeightStack
import com.stoicstrides.exercitium.ui.fx.LocalFx
import com.stoicstrides.exercitium.ui.theme.Buzz
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.Motion
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class SetMode { READY, RUNNING, ASK, REST }

private enum class TopCard { WEIGHT, DURATION, REPS, DISTANCE, AIM, NONE }

/** Seconds per rep for the lifting plates when the exercise has no pace of its own. */
private const val EASY_PACE = 3.4

/**
 * One exercise's sets. The page stays put while its sets go by: the card on top changes between the
 * weight and the reps, and the one ring goes START, 3-2-1, STOP, then swings round to the rest.
 */
@Composable
internal fun SetPage(
    step: FocusStep,
    ui: WorkoutUi,
    vm: WorkoutViewModel,
    settings: AppSettings,
    lastTime: Map<Long, List<WorkoutSet>>,
    onMenu: (SetInfo, MenuAction) -> Unit,
    onChangeSettings: ((AppSettings) -> AppSettings) -> Unit,
    onDialog: (WorkoutDialog) -> Unit,
) {
    val (info, mode) = when (step) {
        is FocusStep.Ready -> step.info to SetMode.READY
        is FocusStep.Running -> step.info to SetMode.RUNNING
        is FocusStep.Ask -> step.info to SetMode.ASK
        is FocusStep.Rest -> step.next to SetMode.REST
        is FocusStep.PickExercise -> return
    }
    val set = info.set
    val type = info.row.exerciseType
    val exerciseId = info.row.entry.exerciseId
    val timers by vm.timers.state.collectAsStateWithLifecycle()
    val records by vm.records.collectAsStateWithLifecycle()
    val histories by vm.histories.collectAsStateWithLifecycle()
    val fx = LocalFx.current
    val snacks = LocalSnacks.current
    val feel = Ex.feel
    val reduced = Ex.reducedMotion
    val ownSets = ui.setsFor(info.row.entry.id)
    val done = ownSets.filter { it.isDone }
    // Before the first set, the one to compare with is last time's first.
    val previous = done.lastOrNull() ?: lastTime[exerciseId].orEmpty().firstOrNull()
    // Weights typed for this exercise stay on the stack while you're here; ones you log stay until you remove them.
    val typed = remember(exerciseId) { mutableStateListOf<Double>() }
    val storedKg = set.weightKg ?: 0.0
    LaunchedEffect(set.id, storedKg) { if (storedKg > 0 && typed.none { abs(it - storedKg) < 0.001 }) typed += storedKg }
    val picker = info.row.exercisePicker ?: settings.weightPicker
    val history = histories[exerciseId].orEmpty()
    val rungs = remember(picker, settings.weightStepsKg, settings.removedWeights, settings.gymWeightUnit, history, typed.toList(), storedKg) {
        RungLogic.forPicker(picker, settings.weightStepsKg, settings.gymWeightUnit, history, (typed + storedKg).distinct()) { settings.weightRemovedAt(exerciseId, it) }
    }
    var sheet by remember { mutableStateOf<OptionsSheet?>(null) }
    var startedTap by remember { mutableLongStateOf(0L) }

    // ---- The timers behind the ring
    val rest = timers.countdown?.takeIf { it.kind == CountdownKind.REST && mode == SetMode.REST }
    val watch = timers.stopwatch?.takeIf { it.setId == set.id }
    val hold = timers.countdown?.takeIf { it.kind == CountdownKind.SET && it.setId == set.id }
    val now = rememberNowState(running = rest?.running == true || watch?.running == true || hold?.running == true)
    val startsAt = watch?.startedAt ?: hold?.startsAt
    val countIn by remember(startsAt) { derivedStateOf { TimerMath.countInLeft(startsAt, now.value) } }
    val counting = mode == SetMode.RUNNING && countIn > 0
    val seconds by remember(mode, rest, watch, hold, set.durationSec) {
        derivedStateOf {
            when {
                rest != null -> ceil(TimerMath.remainingMs(rest, now.value) / 1000.0).toInt()
                mode == SetMode.RUNNING && watch != null -> (TimerMath.elapsedMs(watch, now.value) / 1000).toInt()
                mode == SetMode.RUNNING && hold != null -> ceil(TimerMath.remainingMs(hold, now.value) / 1000.0).toInt()
                mode == SetMode.ASK || type == ExerciseType.TIME -> set.durationSec ?: 0
                else -> 0
            }
        }
    }
    var counted by remember { mutableStateOf(false) }
    LaunchedEffect(countIn, mode) {
        when {
            counting -> Buzz.count(countIn)
            counted && mode == SetMode.RUNNING -> Buzz.go()
        }
        counted = counting
    }
    // The last three seconds of a rest or a timed set.
    val ending = seconds in 1..3 && (rest?.running == true || (mode == SetMode.RUNNING && !counting && hold?.running == true))
    LaunchedEffect(ending, seconds) { if (ending) Buzz.rest() }

    val lift = rememberPlateLift(
        lifting = settings.platesLiftOn && !reduced && mode == SetMode.RUNNING && !counting && watch?.running == true && type == ExerciseType.WEIGHT_REPS,
        startedAt = watch?.startedAt,
        pace = info.row.exerciseTargetPace?.takeIf { it > 0.5 } ?: EASY_PACE,
        dropWhen = if (mode == SetMode.REST) set.id else null,
        enabled = settings.platesLiftOn && !reduced,
    )

    // ---- Swiping to the next or previous exercise that still has sets to do
    val open = ui.exercises
        .filter { it.entry.status == ExerciseStatus.ACTIVE && (it.entry.id == info.row.entry.id || ui.setsFor(it.entry.id).any { s -> !s.isDone }) }
        .sortedBy { it.entry.position }
    val here = open.indexOfFirst { it.entry.id == info.row.entry.id }
    val canSwipe = mode == SetMode.READY || mode == SetMode.REST
    val swipe = rememberExerciseSwipe(
        before = open.getOrNull(here - 1).takeIf { canSwipe },
        after = open.getOrNull(here + 1).takeIf { canSwipe },
        enabled = canSwipe,
    ) { vm.goToExercise(it.entry.id) }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .then(swipe.gesture)
            .graphicsLayer { translationX = swipe.offset.value },
    ) {
        // In Abyss, the whole page goes down with the weight.
        if (Ex.family == ThemeFamily.ABYSS) {
            val spot = rungs.all.indexOfLast { it <= storedKg + 0.001 }.coerceAtLeast(0) / (rungs.all.size - 1).coerceAtLeast(1).toFloat()
            val depth by animateFloatAsState(if (rungs.all.isEmpty()) 0f else spot, if (reduced) snap() else tween(900), label = "depth")
            val sway = rememberSway()
            val c = Ex.colors
            val glassy = LocalGlass.current != null
            Canvas(Modifier.fillMaxSize()) {
                if (!glassy) (if (c.isDark) Color.Black.copy(alpha = 0.6f * depth) else c.accent.copy(alpha = 0.13f * depth)).let { dim ->
                    drawRect(Brush.verticalGradient(0f to dim.copy(alpha = 0f), 0.4f to dim, 1f to dim))
                }
                snow(c, sway.floatValue, 40, sink = depth)
            }
        }
        val cardHeight = (maxHeight * 0.36f).coerceIn(188.dp, 262.dp)
        // In a short window (two apps on screen, or a phone on its side) the page scrolls instead of squashing.
        val short = maxHeight < 500.dp
        Column(Modifier.fillMaxSize().then(if (short) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(horizontal = 18.dp, vertical = 4.dp)) {
            SetHeader(info, open, here) { sheet = OptionsSheet.EXERCISE }
            Spacer(Modifier.height(8.dp))

            val card = when {
                mode == SetMode.ASK -> if (type == ExerciseType.DISTANCE_TIME) TopCard.DISTANCE else TopCard.REPS
                type == ExerciseType.WEIGHT_REPS -> TopCard.WEIGHT
                type == ExerciseType.TIME -> TopCard.DURATION
                type == ExerciseType.REPS -> TopCard.AIM
                else -> TopCard.NONE
            }
            AnimatedContent(
                targetState = card,
                transitionSpec = {
                    if (reduced) fadeIn(tween(Motion.QUICK)) togetherWith fadeOut(tween(Motion.QUICK))
                    else (fadeIn(tween(Motion.MEDIUM)) + scaleIn(feel.settle(), initialScale = 0.94f)) togetherWith
                        (fadeOut(tween(Motion.QUICK)) + scaleOut(tween(Motion.QUICK), targetScale = 0.97f))
                },
                label = "topCard",
            ) { which ->
                when (which) {
                    TopCard.WEIGHT -> WeightCard(
                        info = info,
                        picker = picker,
                        rungs = rungs,
                        lastText = if (done.isNotEmpty()) "Last set" else "Last time",
                        lastKg = previous?.weightKg,
                        settings = settings,
                        height = cardHeight,
                        enabled = !counting && mode != SetMode.RUNNING,
                        lift = { lift.floatValue },
                        onPick = { kg -> vm.setValue(set.id, SetField.WEIGHT, kg) },
                        onType = { onDialog(WorkoutDialog.Entry(set.id, SetField.WEIGHT)) },
                    )
                    TopCard.REPS -> RepsCard(info, previous?.reps, settings, vm, onDialog)
                    TopCard.DURATION -> DurationCard(set, previous?.durationSec, mode != SetMode.RUNNING, vm, onDialog)
                    TopCard.DISTANCE -> ExCard(title = "How far?") {
                        FieldStepper(set, SetField.DISTANCE, settings, vm) { id, f -> onDialog(WorkoutDialog.Entry(id, f)) }
                    }
                    TopCard.AIM -> MutedText("Aim: ${set.reps ?: 0} reps", Modifier.fillMaxWidth())
                    TopCard.NONE -> Spacer(Modifier.fillMaxWidth())
                }
            }

            // ---- The ring
            val small by animateFloatAsState(if (mode == SetMode.ASK) 0.8f else 1f, if (reduced) snap() else feel.settle(), label = "ringSize")
            TimerRing(
                modifier = Modifier
                    .then(if (short) Modifier.height(250.dp) else Modifier.weight(1f))
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .graphicsLayer {
                        scaleX = small
                        scaleY = small
                    },
                topLabel = "Set ${info.number} of ${info.of}",
                time = if (counting) "$countIn" else Units.formatDuration(seconds),
                label = when {
                    mode == SetMode.ASK -> "SET TIME"
                    rest != null -> if (rest.running) "REST" else "PAUSED"
                    counting -> "GET READY"
                    mode == SetMode.RUNNING -> "STOP"
                    else -> "START"
                },
                hint = when {
                    mode == SetMode.ASK -> "Tap to change"
                    rest != null -> "Tap to start now"
                    counting -> "Tap to cancel"
                    else -> null
                },
                fraction = {
                    val t = now.value
                    when {
                        mode == SetMode.ASK -> 1f
                        counting -> if (hold != null) 1f else 1f - ((startsAt ?: t) - t) / (settings.countInSeconds * 1000f).coerceAtLeast(1f)
                        mode == SetMode.RUNNING && watch != null -> (TimerMath.elapsedMs(watch, t) % 60_000L) / 60_000f
                        mode == SetMode.RUNNING && hold != null -> TimerMath.fractionLeft(hold, t)
                        type == ExerciseType.TIME -> 1f
                        else -> 0f
                    }
                },
                pulse = mode == SetMode.READY,
                beat = if (counting) countIn else if (ending) seconds else null,
                beatSize = if (counting) 0.02f + (3 - countIn).coerceAtLeast(0) * 0.015f else 0.02f,
                wave = if (counting) null else "$mode-${set.id}",
                rest = rest?.let { r ->
                    RingRest(
                        leftSec = { TimerMath.remainingMs(r, now.value) / 1000f },
                        turnSec = settings.restSeconds.coerceAtLeast(5),
                        onSet = vm.timers::setRemaining,
                    )
                },
                onTap = {
                    when {
                        // The second half of a double tap on START isn't a STOP.
                        mode == SetMode.RUNNING && System.nanoTime() - startedTap < 600_000_000L -> Unit
                        mode == SetMode.ASK -> {
                            Buzz.press()
                            onDialog(WorkoutDialog.Entry(set.id, SetField.DURATION))
                        }
                        counting -> {
                            Buzz.press()
                            vm.cancelSetTiming(info)
                        }
                        mode == SetMode.RUNNING -> {
                            Buzz.stop()
                            vm.stopSet(info, settings)
                        }
                        else -> {
                            // With a count-in, "3" is the first thing felt.
                            startedTap = System.nanoTime()
                            if (settings.countInSeconds == 0) Buzz.go()
                            vm.startSet(info, settings)
                        }
                    }
                },
            )

            // ---- Below the ring
            when (mode) {
                SetMode.REST -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (rest?.running == false) {
                        // Paused from the notification.
                        ExButton("Resume", onClick = { vm.timers.resumeCountdown() }, kind = ButtonKind.Secondary, haptic = { Buzz.firm() }, modifier = Modifier.weight(2f))
                    } else {
                        ExButton("−15 s", onClick = { vm.timers.addTime(-15) }, kind = ButtonKind.Secondary, haptic = { Buzz.tick() }, modifier = Modifier.weight(1f))
                        ExButton("+15 s", onClick = { vm.timers.addTime(15) }, kind = ButtonKind.Secondary, haptic = { Buzz.tick() }, modifier = Modifier.weight(1f))
                    }
                    ExButton("Skip", onClick = { vm.timers.stopCountdown() }, modifier = Modifier.weight(1f))
                }
                SetMode.RUNNING -> ExButton(
                    "Cancel this set's timer",
                    onClick = { vm.cancelSetTiming(info) },
                    kind = ButtonKind.Secondary,
                    modifier = Modifier.fillMaxWidth(),
                )
                SetMode.ASK -> {
                    ExButton(
                        "Save set",
                        icon = Icons.Filled.Check,
                        haptic = { Buzz.save() },
                        onClick = {
                            if (settings.setFlareOn) fx.flare()
                            vm.saveSet(set.id, settings)
                            snacks.show("Set saved", "Undo") { vm.undoSave(set.id) }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                    )
                    ExButton("Discard this time", onClick = { vm.discardTiming(set.id) }, kind = ButtonKind.Quiet, modifier = Modifier.fillMaxWidth())
                }
                SetMode.READY -> Unit
            }
            if (mode == SetMode.READY || mode == SetMode.REST) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Go straight into the next set after rest", style = Ex.type.bodySmall, color = Ex.colors.text, modifier = Modifier.weight(1f))
                    Switch(
                        checked = settings.autoNextSet,
                        onCheckedChange = { on -> onChangeSettings { it.copy(autoNextSet = on) } },
                        modifier = Modifier.semantics { contentDescription = "Go straight into the next set after rest" },
                    )
                }
            }
            if (mode != SetMode.ASK) {
                SetNotes(info, done.lastOrNull(), records[exerciseId].orEmpty(), lastTime[exerciseId].orEmpty(), settings)
            }
            Spacer(Modifier.navigationBarsPadding().height(4.dp))
        }
    }

    when (sheet) {
        null -> Unit
        OptionsSheet.EXERCISE -> ExerciseOptionsSheet(
            info = info,
            settings = settings,
            canSwap = done.isEmpty(),
            hasPrevious = done.isNotEmpty(),
            // Not while a set is being lifted or saved with it.
            added = if (type == ExerciseType.WEIGHT_REPS && (mode == SetMode.READY || mode == SetMode.REST)) rungs.own.sorted() else emptyList(),
            onRemoveWeight = { kg ->
                sheet = null
                Buzz.firm()
                val before = settings.weightRemovedAt(exerciseId, kg)
                val was = typed.toList()
                // Sets still to do with it move to the nearest weight that's left.
                val left = Rungs(rungs.all - kg)
                val moved = ownSets.filter { s -> !s.isDone && s.weightKg?.let { abs(it - kg) < 0.005 } == true }
                typed.removeAll { abs(it - kg) < 0.005 }
                onChangeSettings { it.withWeightRemoved(exerciseId, kg, System.currentTimeMillis()) }
                moved.forEach { vm.setValue(it.id, SetField.WEIGHT, left.all[left.indexOf(kg)]) }
                snacks.show("${Units.formatGymWeight(kg, settings.gymWeightUnit)} removed", "Undo") {
                    onChangeSettings { it.withWeightRemoved(exerciseId, kg, before) }
                    was.forEach { w -> if (w !in typed) typed += w }
                    moved.forEach { vm.setValue(it.id, SetField.WEIGHT, kg) }
                }
            },
            onPicker = { vm.setWeightPicker(exerciseId, it) },
            onEffects = { sheet = OptionsSheet.EFFECTS },
            onAction = {
                sheet = null
                onMenu(info, it)
            },
            onDismiss = { sheet = null },
        )
        OptionsSheet.EFFECTS -> EffectsSheet(settings, onChangeSettings) { sheet = null }
    }
}

// ---------------------------------------------------------------- Header and notes

@Composable
private fun SetHeader(info: SetInfo, open: List<WorkoutExerciseRow>, here: Int, onOptions: () -> Unit) {
    val c = Ex.colors
    val feel = Ex.feel
    Row(verticalAlignment = Alignment.Top) {
        // Same width as the menu button, so the name sits in the true centre.
        Spacer(Modifier.width(48.dp))
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                info.row.exerciseName,
                style = Ex.type.display.copy(fontSize = 28.sp, lineHeight = 33.sp),
                color = c.text,
                textAlign = TextAlign.Center,
            )
            info.row.exerciseNotes?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = Ex.type.bodySmall.copy(fontStyle = FontStyle.Italic), color = c.textMuted, textAlign = TextAlign.Center)
            }
            if (open.size > 1) {
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    open.forEachIndexed { i, _ ->
                        val wide by animateFloatAsState(if (i == here) 1f else 0f, feel.settle(), label = "dot")
                        Box(
                            Modifier
                                .height(6.dp)
                                .width((6 + 15 * wide.coerceIn(0f, 1.3f)).dp)
                                .plate(CircleShape, if (i == here) c.accent else c.outline, if (i == here) Pane.ACCENT else Pane.RAISED),
                        )
                    }
                }
            }
        }
        IconButton(onClick = onOptions) {
            Icon(Icons.Filled.MoreVert, contentDescription = "Exercise options", tint = c.icon)
        }
    }
}

/** Small reminders while doing an exercise: the best set ever and the set just done (or last time's first). */
@Composable
private fun SetNotes(info: SetInfo, previousHere: WorkoutSet?, records: List<PersonalBest>, lastTime: List<WorkoutSet>, settings: AppSettings) {
    val c = Ex.colors
    fun text(set: WorkoutSet) = WorkoutLogic.summary(info.row.exerciseType, set, settings.gymWeightUnit, settings.distanceUnit)
    val bestPb = records.firstOrNull { it.kind == PbKind.HEAVIEST || it.kind == PbKind.LIGHTEST } ?: records.firstOrNull()
    val bestWhen = bestPb?.let {
        val day = LocalDate.ofEpochDay(it.epochDay)
        if (day == LocalDate.now()) "today" else day.format(DateTimeFormatter.ofPattern("d MMM", Locale.UK))
    }
    val previous = previousHere ?: lastTime.firstOrNull()
    if (bestPb == null && previous == null) return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .plate(RoundedCornerShape(12.dp), c.surface, Pane.CARD, c.outline, 1.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        if (bestPb != null) {
            Column(Modifier.weight(1f)) {
                MutedText("Best ever · $bestWhen")
                Text(text(bestPb.set), style = Ex.type.bodySmall, color = c.text)
            }
        }
        if (previous != null) {
            Column(Modifier.weight(1f)) {
                MutedText(if (previousHere != null) "Previous set" else "First set last time")
                Text(text(previous), style = Ex.type.bodySmall, color = c.text)
            }
        }
    }
}

// ---------------------------------------------------------------- Choosing the weight

@Composable
private fun WeightCard(
    info: SetInfo,
    picker: WeightPicker,
    rungs: Rungs,
    lastText: String,
    lastKg: Double?,
    settings: AppSettings,
    height: Dp,
    enabled: Boolean,
    lift: () -> Float,
    onPick: (Double) -> Unit,
    onType: () -> Unit,
) {
    val unit = settings.gymWeightUnit
    val stored = info.set.weightKg ?: 0.0
    // What's shown while choosing. The saved value catches up behind it, so a fast slide never jumps back.
    var kg by remember(info.set.id) { mutableStateOf(stored) }
    LaunchedEffect(info.set.id, stored) {
        if (abs(kg - stored) > 0.001) {
            delay(140)
            kg = stored
        }
    }
    val index = rungs.indexOf(kg)
    val lastIndex = lastKg?.let { l -> rungs.all.indexOfFirst { abs(it - l) < 0.005 }.takeIf { it >= 0 } }
    fun choose(i: Int) {
        val v = rungs.all.getOrNull(i) ?: return
        kg = v
        onPick(v)
    }
    fun step(d: Int) {
        if (!enabled) return
        if (picker == WeightPicker.BUTTONS) {
            kg = Units.stepGymWeightLadder(kg, unit, settings.weightStepsKg, d)
            onPick(kg)
        } else {
            choose((index + d).coerceIn(0, rungs.all.lastIndex.coerceAtLeast(0)))
        }
    }
    val text = Units.formatGymNumber(kg, unit)
    val symbol = Units.gymSymbol(unit)
    val last = lastKg?.let { "$lastText ${Units.formatGymWeight(it, unit)}" } ?: "First time"
    val stack = picker == WeightPicker.STACK && settings.weightStepsKg.any { it > 0 }
    val c = Ex.colors

    ExCard {
        when {
            stack -> Row(Modifier.fillMaxWidth().height(height - 36.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Text("What weight?", style = Ex.type.title, color = c.text, maxLines = 1)
                    Spacer(Modifier.weight(1f))
                    BigNumber(text, kg, symbol, enabled, onType)
                    MutedText(last)
                    Spacer(Modifier.weight(1f))
                    Row(Modifier.locked(!enabled), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StepButton("−", "Lighter", size = 54.dp) { step(-1) }
                        StepButton("+", "Heavier", size = 54.dp) { step(1) }
                    }
                }
                WeightStack(
                    rungs = rungs,
                    selected = index,
                    label = { Units.formatGymNumber(it, unit) },
                    onPick = { i ->
                        if (i == lastIndex) Buzz.firm() else Buzz.tick()
                        choose(i)
                    },
                    enabled = enabled,
                    lift = lift,
                    modifier = Modifier.width(176.dp).fillMaxHeight(),
                )
            }
            else -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("What weight?", style = Ex.type.title, color = c.text, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    StepButton("−", "Lighter", Modifier.locked(!enabled)) { step(-1) }
                    BigNumber(text, kg, symbol, enabled, onType)
                    StepButton("+", "Heavier", Modifier.locked(!enabled)) { step(1) }
                }
                if (picker != WeightPicker.BUTTONS) {
                    Dial(
                        count = rungs.all.size,
                        index = index,
                        label = { Units.formatGymNumber(rungs.all[it], unit) },
                        onIndex = { if (enabled) choose(it) },
                        description = "Weight dial",
                        special = rungs::isOwn,
                        firmAt = lastIndex,
                        modifier = Modifier.locked(!enabled).plate(RoundedCornerShape(12.dp), c.surfaceRaised, Pane.RAISED),
                    )
                }
                MutedText(last)
            }
        }
    }
}

/** Controls that can't be used while a set is running: faded, and deaf to touches. */
@Composable
private fun Modifier.locked(locked: Boolean): Modifier = if (!locked) this else (if (LocalGlass.current != null) graphicsLayer { fade(0.5f, true) } else alpha(0.5f)).pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}

/** The number being chosen. Tap it to type one instead. */
@Composable
private fun BigNumber(text: String, value: Double, unit: String, enabled: Boolean, onType: () -> Unit) {
    val size = when {
        text.length <= 3 -> 54
        text.length == 4 -> 44
        else -> 36
    }
    Row(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClickLabel = "Type a value") {
                Buzz.press()
                onType()
            }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        RollingNumber(value = value, text = text, style = Ex.type.number.copy(fontSize = size.sp, lineHeight = (size + 4).sp))
        Text(" $unit", style = Ex.type.title, color = Ex.colors.textMuted, modifier = Modifier.padding(bottom = (size * 0.14f).dp))
    }
}

// ---------------------------------------------------------------- Reps and time

@Composable
private fun RepsCard(info: SetInfo, lastReps: Int?, settings: AppSettings, vm: WorkoutViewModel, onDialog: (WorkoutDialog) -> Unit) {
    val c = Ex.colors
    val set = info.set
    val stored = set.reps ?: 0
    var reps by remember(set.id) { mutableStateOf(stored) }
    LaunchedEffect(set.id, stored) {
        if (reps != stored) {
            delay(140)
            reps = stored
        }
    }
    fun choose(n: Int) {
        reps = n.coerceIn(0, 999)
        vm.setValue(set.id, SetField.REPS, reps.toDouble())
    }
    val target = info.row.exerciseTargetPace
    val shownSet = set.copy(reps = reps)
    val pace = WorkoutLogic.secondsPerRep(shownSet)
    val tooFast = WorkoutLogic.tooFast(shownSet, target)
    LaunchedEffect(tooFast) { if (tooFast) Buzz.firm() }

    ExCard {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("How many reps?", style = Ex.type.title, color = c.text, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                StepButton("−", "Fewer reps") { choose(reps - 1) }
                BigNumber("$reps", reps.toDouble(), "reps", true) { onDialog(WorkoutDialog.Entry(set.id, SetField.REPS)) }
                StepButton("+", "More reps") { choose(reps + 1) }
            }
            Dial(
                count = maxOf(61, reps + 21),
                index = reps,
                label = { "$it" },
                onIndex = ::choose,
                description = "Reps dial",
                spacing = 50.dp,
                firmAt = lastReps,
                modifier = Modifier.plate(RoundedCornerShape(12.dp), c.surfaceRaised, Pane.RAISED),
            )
            val weight = if (info.row.exerciseType == ExerciseType.WEIGHT_REPS) Units.formatGymWeight(set.weightKg ?: 0.0, settings.gymWeightUnit) else null
            if (tooFast && target != null && pace != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = c.danger, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "${Units.formatNumber(pace, 1)} s per rep: faster than your ${Units.formatNumber(target, 1)} s target. Slow it down.",
                        style = Ex.type.bodySmall,
                        color = c.danger,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                MutedText(
                    listOfNotNull(
                        weight,
                        pace?.let { "${Units.formatNumber(it, 1)} s per rep" },
                        if (pace != null && target != null) "on pace" else null,
                    ).joinToString(" · ").ifBlank { " " },
                )
            }
        }
    }
}

/** Five-second stops for a timed set. */
@Composable
private fun DurationCard(set: WorkoutSet, lastSec: Int?, enabled: Boolean, vm: WorkoutViewModel, onDialog: (WorkoutDialog) -> Unit) {
    val c = Ex.colors
    val stored = set.durationSec ?: 0
    var sec by remember(set.id) { mutableStateOf(stored) }
    LaunchedEffect(set.id, stored) {
        if (sec != stored) {
            delay(140)
            sec = stored
        }
    }
    val stops = remember(stored, lastSec) { ((1..240).map { it * 5 } + listOfNotNull(stored.takeIf { it > 0 }, lastSec?.takeIf { it > 0 })).distinct().sorted() }
    val index = stops.indices.minBy { abs(stops[it] - sec) }
    fun choose(i: Int) {
        sec = stops[i.coerceIn(0, stops.lastIndex)]
        vm.setValue(set.id, SetField.DURATION, sec.toDouble())
    }
    ExCard {
        Column(Modifier.locked(!enabled), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("How long?", style = Ex.type.title, color = c.text, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                StepButton("−", "Shorter") { choose(index - 1) }
                BigNumber(Units.formatDuration(sec), sec.toDouble(), "", enabled) { onDialog(WorkoutDialog.Entry(set.id, SetField.DURATION)) }
                StepButton("+", "Longer") { choose(index + 1) }
            }
            Dial(
                count = stops.size,
                index = index,
                label = { Units.formatDuration(stops[it]) },
                onIndex = ::choose,
                description = "Time dial",
                spacing = 56.dp,
                firmAt = lastSec?.let { l -> stops.indexOf(l) },
                modifier = Modifier.plate(RoundedCornerShape(12.dp), c.surfaceRaised, Pane.RAISED),
            )
            lastSec?.let { MutedText("Last time ${Units.formatDuration(it)}") }
        }
    }
}

// ---------------------------------------------------------------- Movement

/**
 * How high the chosen plates are, in dp. While a set runs they rise and fall once a rep; when it
 * stops they drop, and they land once more as the rest begins.
 */
@Composable
private fun rememberPlateLift(lifting: Boolean, startedAt: Long?, pace: Double, dropWhen: Any?, enabled: Boolean): FloatState {
    val lift = remember { mutableFloatStateOf(0f) }
    val feel = Ex.feel
    var dropped by remember { mutableStateOf(dropWhen) }

    suspend fun fall() {
        var speed = 0f
        var bounces = if (feel.bouncy) 3 else 1
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1e9f).coerceIn(0f, 0.034f)
            last = now
            speed -= 620f * dt
            var y = lift.floatValue + speed * dt
            if (y <= 0f) {
                y = 0f
                speed = if (bounces-- > 0) -speed * (if (feel.bouncy) 0.45f else 0.18f) else 0f
            }
            lift.floatValue = y
            if (y == 0f && speed == 0f) return
        }
    }
    LaunchedEffect(lifting, startedAt) {
        if (lifting && startedAt != null) {
            while (true) withFrameNanos {
                val t = (System.currentTimeMillis() - startedAt).coerceAtLeast(0) / 1000.0
                lift.floatValue = ((1 - cos(t * 2 * PI / pace)) / 2 * 20).toFloat()
            }
        } else if (lift.floatValue > 0f) {
            fall()
        }
    }
    LaunchedEffect(dropWhen) {
        if (enabled && dropWhen != null && dropWhen != dropped) {
            lift.floatValue = 18f
            fall()
        }
        dropped = dropWhen
    }
    return lift
}

private class ExerciseSwipe(val offset: Animatable<Float, *>, val gesture: Modifier)

/** Drag the page sideways to change exercise. Clicks when it's far enough to let go. */
@Composable
private fun rememberExerciseSwipe(
    before: WorkoutExerciseRow?,
    after: WorkoutExerciseRow?,
    enabled: Boolean,
    onGo: (WorkoutExerciseRow) -> Unit,
): ExerciseSwipe {
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val feel = Ex.feel
    val prev by rememberUpdatedState(before)
    val next by rememberUpdatedState(after)
    val go by rememberUpdatedState(onGo)
    val gesture = if (!enabled) Modifier else Modifier.pointerInput(Unit) {
        val far = 84.dp.toPx()
        var x = 0f
        var over = false
        fun target() = if (x < 0) next else prev
        detectHorizontalDragGestures(
            onDragStart = {
                x = offset.value
                over = false
            },
            onDragEnd = {
                val to = target()
                scope.launch {
                    if (over && to != null) {
                        go(to)
                        // The page change carries on from here; this one just clears off.
                        offset.animateTo(if (x < 0) -size.width.toFloat() else size.width.toFloat(), tween(Motion.MEDIUM, easing = FastOutLinearInEasing))
                    } else {
                        offset.animateTo(0f, feel.slide())
                    }
                }
            },
            onDragCancel = { scope.launch { offset.animateTo(0f, feel.slide()) } },
        ) { change, amount ->
            change.consume()
            x += amount
            val possible = target() != null
            val nowOver = possible && abs(x) > far
            if (nowOver != over) {
                over = nowOver
                if (over) Buzz.firm() else Buzz.tick()
            }
            scope.launch { offset.snapTo(if (possible) x else x * 0.25f) }
        }
    }
    return ExerciseSwipe(offset, gesture)
}
