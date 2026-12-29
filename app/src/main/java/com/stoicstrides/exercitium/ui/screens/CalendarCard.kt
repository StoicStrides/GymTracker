package com.stoicstrides.exercitium.ui.screens

import com.stoicstrides.exercitium.ui.scene.BowPainter
import androidx.compose.ui.draw.drawBehind
import com.stoicstrides.exercitium.data.settings.ThemeFamily
import com.stoicstrides.exercitium.ui.scene.gymDay
import com.stoicstrides.exercitium.ui.scene.Satin
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import com.stoicstrides.exercitium.ui.glass.Pane
import com.stoicstrides.exercitium.ui.glass.plate
import com.stoicstrides.exercitium.ui.components.rememberPressScale
import com.stoicstrides.exercitium.ui.theme.Motion
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.stoicstrides.exercitium.ui.components.IconButton
import com.stoicstrides.exercitium.ui.glass.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stoicstrides.exercitium.data.db.WorkoutDay
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.ui.GymViewModel
import com.stoicstrides.exercitium.ui.components.ButtonKind
import com.stoicstrides.exercitium.ui.components.ExButton
import com.stoicstrides.exercitium.ui.components.ExCard
import com.stoicstrides.exercitium.ui.components.MutedText
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.Haptics
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private sealed interface DaySheet {
    data class Pick(val workouts: List<WorkoutDay>) : DaySheet
    data class Backfill(val day: LocalDate) : DaySheet
}

/**
 * Month calendar marking gym days, and this week's count (no streaks).
 * Tap a gym day to open it; tap an empty past day to log a workout for it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarCard(settings: AppSettings, gymVm: GymViewModel, onOpenWorkout: (Long) -> Unit) {
    val c = Ex.colors
    val view = LocalView.current
    val today by gymVm.today.collectAsStateWithLifecycle()
    var monthText by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    // A new month begins: move on to it, unless an older one is being looked at.
    var seen by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    LaunchedEffect(today) {
        val current = YearMonth.from(today).toString()
        if (monthText == seen || YearMonth.parse(monthText) > YearMonth.from(today)) monthText = current
        seen = current
    }
    val month = YearMonth.parse(monthText)
    val weekCount by gymVm.weekGymDays.collectAsStateWithLifecycle()
    var sheet by remember { mutableStateOf<DaySheet?>(null) }
    val reduced = Ex.reducedMotion
    val feel = Ex.feel
    fun go(by: Int): Boolean {
        val to = month.plusMonths(by.toLong())
        if (to > YearMonth.from(today)) return false
        monthText = to.toString()
        return true
    }

    ExCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { go(-1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month", tint = c.icon)
            }
            Text(
                month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.UK)),
                style = Ex.type.title,
                color = c.text,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            val atCurrent = month >= YearMonth.from(today)
            IconButton(onClick = { go(1) }, enabled = !atCurrent) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month", tint = if (atCurrent) c.outline else c.text)
            }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Text(it, style = Ex.type.bodySmall, color = c.textMuted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        // Swipe sideways to change month; each month slides in from its own side.
        AnimatedContent(
            targetState = month,
            transitionSpec = {
                if (reduced) {
                    fadeIn(tween(Motion.QUICK)) togetherWith fadeOut(tween(Motion.QUICK))
                } else {
                    val dir = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(feel.slide()) { w -> dir * w } + fadeIn(tween(Motion.MEDIUM))) togetherWith
                        (slideOutHorizontally(feel.slide()) { w -> -dir * w } + fadeOut(tween(Motion.MEDIUM))) using SizeTransform(clip = true) { _, _ -> feel.slide() }
                }
            },
            label = "month",
            modifier = Modifier.pointerInput(monthText) {
                var x = 0f
                var gone = false
                detectHorizontalDragGestures(onDragStart = { x = 0f; gone = false }) { change, amount ->
                    change.consume()
                    x += amount
                    if (!gone && kotlin.math.abs(x) > 56.dp.toPx()) {
                        gone = true
                        if (go(if (x < 0) 1 else -1)) Haptics.firm(view) else Haptics.tick(view)
                    }
                }
            },
        ) { month ->
        val days by remember(month) { gymVm.workoutDays(month) }.collectAsStateWithLifecycle(emptyList())
        val byDay = days.groupBy { it.epochDay }
        val first = month.atDay(1)
        val lead = first.dayOfWeek.value - 1 // Monday first
        val cells = lead + month.lengthOfMonth()
        val rows = (cells + 6) / 7
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (r in 0 until rows) {
                Row(Modifier.fillMaxWidth()) {
                    for (col in 0 until 7) {
                        val dayNum = r * 7 + col - lead + 1
                        Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                            if (dayNum in 1..month.lengthOfMonth()) {
                                val date = month.atDay(dayNum)
                                val trained = byDay[date.toEpochDay()].orEmpty()
                                val future = date.isAfter(today)
                                DayCell(
                                    day = dayNum,
                                    trained = trained.isNotEmpty(),
                                    isToday = date == today,
                                    future = future,
                                    order = dayNum,
                                    onClick = {
                                        Haptics.press(view)
                                        sheet = when {
                                            trained.size == 1 -> { onOpenWorkout(trained.first().id); null }
                                            trained.size > 1 -> DaySheet.Pick(trained)
                                            else -> DaySheet.Backfill(date)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        }
        MutedText(
            when (weekCount) {
                0 -> "No gym days yet this week"
                1 -> "1 gym day this week"
                else -> "$weekCount gym days this week"
            },
        )
    }

    when (val s = sheet) {
        null -> Unit
        is DaySheet.Pick -> DayChoiceSheet(
            title = LocalDate.ofEpochDay(s.workouts.first().epochDay).format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK)),
            onDismiss = { sheet = null },
        ) {
            s.workouts.forEach { w ->
                ListRow(title = w.routineName ?: "Workout", subtitle = null, onClick = {
                    sheet = null
                    onOpenWorkout(w.id)
                })
            }
        }
        is DaySheet.Backfill -> {
            val routines by gymVm.routines.collectAsStateWithLifecycle()
            DayChoiceSheet(
                title = "Log a workout on " + s.day.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK)),
                onDismiss = { sheet = null },
            ) {
                MutedText("Sets start from your previous numbers. Adjust them after.")
                routines.filter { it.exerciseCount > 0 }.forEach { r ->
                    ListRow(title = r.routine.name, subtitle = "${r.exerciseCount} exercises", onClick = {
                        sheet = null
                        gymVm.backfill(r.routine.id, s.day.toEpochDay(), settings.gymWeightUnit, onOpenWorkout)
                    })
                }
                ExButton("Empty workout", onClick = {
                    sheet = null
                    gymVm.backfill(null, s.day.toEpochDay(), settings.gymWeightUnit, onOpenWorkout)
                }, kind = ButtonKind.Secondary, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun DayCell(day: Int, trained: Boolean, isToday: Boolean, future: Boolean, order: Int, onClick: () -> Unit) {
    val c = Ex.colors
    val feel = Ex.feel
    val reduced = Ex.reducedMotion
    // Gym days pop in one after another, in date order.
    val pop = remember { Animatable(if (trained || reduced) (if (reduced) 1f else 0f) else 1f) }
    LaunchedEffect(trained) {
        if (trained && !reduced) {
            pop.snapTo(0f)
            delay(80L + order * 14L)
            pop.animateTo(1f, feel.settle())
        } else {
            pop.snapTo(1f)
        }
    }
    val interaction = remember { MutableInteractionSource() }
    val press by rememberPressScale(interaction, 0.86f)
    val family = Ex.family
    val scene = family == ThemeFamily.ABYSS || family == ThemeFamily.RIBBON
    val bows = remember { BowPainter() }
    val satin = remember(c) { if (family == ThemeFamily.RIBBON) Satin(c) else null }
    Box(
        Modifier
            .graphicsLayer {
                val s = press * (0.3f + 0.7f * pop.value)
                scaleX = s
                scaleY = s
                alpha = pop.value.coerceIn(0f, 1f)
            }
            .padding(3.dp)
            .fillMaxWidth()
            .aspectRatio(1f)
            .then(if (trained && scene) Modifier.drawBehind { gymDay(family, c, satin, bows) } else Modifier)
            .plate(CircleShape, if (trained && !scene) c.accent else androidx.compose.ui.graphics.Color.Transparent, if (trained) Pane.ACCENT else Pane.RAISED)
            .then(if (isToday && !trained) Modifier.border(2.dp, c.accent, CircleShape) else Modifier)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(), enabled = !future, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "$day",
            style = Ex.type.bodySmall,
            color = when {
                trained && scene -> c.text
                trained -> c.onAccent
                future -> c.outline
                else -> c.text
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayChoiceSheet(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Ex.colors.surface,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = Ex.type.title, color = Ex.colors.text)
            content()
            Spacer(Modifier.height(16.dp))
        }
    }
}
