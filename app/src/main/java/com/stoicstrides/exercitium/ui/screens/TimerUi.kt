package com.stoicstrides.exercitium.ui.screens

import android.content.Intent
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import com.stoicstrides.exercitium.ui.glass.ModalBottomSheet
import com.stoicstrides.exercitium.ui.glass.Pane
import com.stoicstrides.exercitium.ui.glass.plate
import com.stoicstrides.exercitium.ui.components.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.domain.units.Units
import com.stoicstrides.exercitium.timers.Countdown
import com.stoicstrides.exercitium.timers.CountdownKind
import com.stoicstrides.exercitium.timers.Stopwatch
import com.stoicstrides.exercitium.timers.TimerController
import com.stoicstrides.exercitium.timers.TimerMath
import com.stoicstrides.exercitium.ui.components.ButtonKind
import com.stoicstrides.exercitium.ui.components.DurationEntryDialog
import com.stoicstrides.exercitium.ui.components.ExButton
import com.stoicstrides.exercitium.ui.components.FieldLabel
import com.stoicstrides.exercitium.ui.components.MutedText
import com.stoicstrides.exercitium.ui.components.NumberStepper
import com.stoicstrides.exercitium.ui.components.rememberPressScale
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.Haptics
import kotlin.math.ceil
import kotlinx.coroutines.delay

/** Current time, refreshed every frame while something runs (once a second with reduced motion). */
@Composable
internal fun rememberNow(running: Boolean): Long = rememberNowState(running).value

/** The same as a state, for reading while drawing or in a derived value without rebuilding the screen each frame. */
@Composable
internal fun rememberNowState(running: Boolean): androidx.compose.runtime.State<Long> {
    val reduced = Ex.reducedMotion
    return produceState(System.currentTimeMillis(), running, reduced) {
        value = System.currentTimeMillis()
        while (running) {
            if (reduced) delay(1_000) else withFrameMillis { }
            value = System.currentTimeMillis()
        }
    }
}

/** One line on the workout page when the phone would say nothing at the end of a rest. */
@Composable
internal fun AlertsOffNote(timers: TimerController, settings: AppSettings, workoutId: Long) {
    val context = LocalContext.current
    var hidden by rememberSaveable(workoutId) { mutableStateOf(false) }
    var on by remember { mutableStateOf(true) }
    LifecycleResumeEffect(settings.timerSound) {
        on = timers.notifications.canAlert(settings.timerSound)
        onPauseOrDispose { }
    }
    if (on || hidden) return
    val c = Ex.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp).plate(RoundedCornerShape(12.dp), c.surfaceRaised, Pane.RAISED).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Notifications are off, so rests end in silence.", style = Ex.type.bodySmall, color = c.text, modifier = Modifier.weight(1f))
        ExButton("Turn on", kind = ButtonKind.Quiet, onClick = {
            runCatching {
                context.startActivity(
                    Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        })
        ExButton("Hide", kind = ButtonKind.Quiet, onClick = { hidden = true })
    }
}

/** Shown above the editor panel while a countdown or stopwatch exists. */
@Composable
fun TimerBar(timers: TimerController, onFinishStopwatch: () -> Unit) {
    val state by timers.state.collectAsStateWithLifecycle()
    val countdown = state.countdown
    val stopwatch = state.stopwatch
    if (countdown == null && stopwatch == null) return
    val now = rememberNow(countdown?.running == true || stopwatch?.running == true)
    val c = Ex.colors
    Column(Modifier.fillMaxWidth().plate(androidx.compose.ui.graphics.RectangleShape, c.surfaceRaised, Pane.CARD)) {
        HorizontalDivider(color = c.outline, thickness = Ex.shapes.cardBorder)
        if (countdown != null) CountdownRow(countdown, now, timers)
        if (stopwatch != null) StopwatchRow(stopwatch, now, timers, onFinishStopwatch)
    }
}

@Composable
private fun CountdownRow(cd: Countdown, now: Long, timers: TimerController) {
    val c = Ex.colors
    val remaining = TimerMath.remainingMs(cd, now)
    val seconds = ceil(remaining / 1000.0).toInt()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ring(fraction = TimerMath.fractionLeft(cd, now), size = 44)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            MutedText(if (cd.running) cd.label else "${cd.label} · paused")
            Text(
                Units.formatDuration(seconds),
                style = Ex.type.number.copy(fontSize = 30.sp, lineHeight = 32.sp),
                color = c.text,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PillButton("−15") { timers.addTime(-15) }
            PillButton("+15") { timers.addTime(15) }
            if (cd.kind == CountdownKind.REST) {
                if (!cd.running) PillButton("Resume") { timers.resumeCountdown() }
                PillButton("Skip", strong = true) { timers.stopCountdown() }
            } else {
                PillButton(if (cd.running) "Pause" else "Go") {
                    if (cd.running) timers.pauseCountdown() else timers.resumeCountdown()
                }
                PillButton("Stop", strong = true) { timers.stopCountdown() }
            }
        }
    }
}

@Composable
private fun StopwatchRow(sw: Stopwatch, now: Long, timers: TimerController, onFinish: () -> Unit) {
    val c = Ex.colors
    val seconds = (TimerMath.elapsedMs(sw, now) / 1000).toInt()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            MutedText(if (sw.running) "Stopwatch" else "Stopwatch · paused")
            Text(Units.formatDuration(seconds), style = Ex.type.number.copy(fontSize = 30.sp, lineHeight = 32.sp), color = c.text)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PillButton(if (sw.running) "Pause" else "Go") {
                if (sw.running) timers.pauseStopwatch() else timers.resumeStopwatch()
            }
            PillButton("Cancel") { timers.cancelStopwatch() }
            PillButton(if (sw.setId != null) "Finish" else "Stop", strong = true) {
                if (sw.setId != null) onFinish() else timers.cancelStopwatch()
            }
        }
    }
}

/** The ring drains smoothly as the countdown runs. */
@Composable
fun Ring(fraction: Float, size: Int) {
    val c = Ex.colors
    Canvas(Modifier.size(size.dp)) {
        val stroke = 5.dp.toPx()
        val inset = stroke / 2
        val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
        drawArc(c.accentSoft, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
        drawArc(c.accent, -90f, 360f * fraction, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
    }
}

@Composable
private fun PillButton(text: String, strong: Boolean = false, onClick: () -> Unit) {
    val c = Ex.colors
    val view = LocalView.current
    val interaction = remember { MutableInteractionSource() }
    val scale by rememberPressScale(interaction, 0.9f)
    Box(
        Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .heightIn(min = 44.dp)
            .plate(Ex.shapes.pill, if (strong) c.accent else c.surface, if (strong) Pane.ACCENT else Pane.CARD, if (strong) c.accent else c.outline, 1.dp)
            .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button) {
                Haptics.tick(view)
                onClick()
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Ex.type.label, color = if (strong) c.onAccent else c.text)
    }
}

/** Rest length, auto-start, custom timers and a free stopwatch. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TimersSheet(
    settings: AppSettings,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    timers: TimerController,
    workoutId: Long?,
    onDismiss: () -> Unit,
) {
    val c = Ex.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editingRest by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var editMode by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = c.surface) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Timers", style = Ex.type.title, color = c.text)

            FieldLabel("Rest")
            NumberStepper(
                value = settings.restSeconds.toDouble(),
                text = Units.formatDuration(settings.restSeconds),
                unit = "min:sec",
                onStep = { d -> onChange { it.copy(restSeconds = (it.restSeconds + 15 * d).coerceIn(15, 900)) } },
                onTapValue = { editingRest = true },
            )
            ExButton(
                "Start rest",
                onClick = {
                    timers.startRest(settings.restSeconds, workoutId)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Start rest when a set is ticked", style = Ex.type.body, color = c.text, modifier = Modifier.weight(1f))
                Switch(checked = settings.autoRest, onCheckedChange = { v -> onChange { it.copy(autoRest = v) } })
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                FieldLabel("Custom timers", Modifier.weight(1f))
                if (settings.customTimers.isNotEmpty()) {
                    ExButton(if (editMode) "Done" else "Edit", onClick = { editMode = !editMode }, kind = ButtonKind.Quiet)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                settings.customTimers.forEach { secs ->
                    PillButton(if (editMode) "${Units.formatDuration(secs)}  ×" else Units.formatDuration(secs), strong = !editMode) {
                        if (editMode) {
                            onChange { s -> s.copy(customTimers = s.customTimers - secs) }
                        } else {
                            timers.startCountdown(CountdownKind.CUSTOM, "Timer", secs, workoutId = workoutId)
                            onDismiss()
                        }
                    }
                }
                PillButton("+ Add") { adding = true }
            }

            ExButton(
                "Start stopwatch",
                onClick = {
                    timers.startStopwatch(null, workoutId)
                    onDismiss()
                },
                kind = ButtonKind.Secondary,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
        }
    }

    if (editingRest) {
        DurationEntryDialog(
            title = "Rest",
            initialSeconds = settings.restSeconds,
            onDismiss = { editingRest = false },
            onConfirm = { secs ->
                editingRest = false
                onChange { it.copy(restSeconds = secs.coerceIn(5, 3600)) }
            },
        )
    }
    if (adding) {
        DurationEntryDialog(
            title = "New timer",
            initialSeconds = 60,
            onDismiss = { adding = false },
            onConfirm = { secs ->
                adding = false
                if (secs > 0) onChange { s -> s.copy(customTimers = (s.customTimers + secs).distinct().sorted()) }
            },
        )
    }
}
