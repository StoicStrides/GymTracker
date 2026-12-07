package com.stoicstrides.exercitium.ui.screens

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
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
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
    val today = remember { LocalDate.now() }
    var monthText by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    val month = YearMonth.parse(monthText)
    val days by remember(month) { gymVm.workoutDays(month) }.collectAsStateWithLifecycle(emptyList())
    val weekCount by gymVm.weekGymDays.collectAsStateWithLifecycle()
    val byDay = days.groupBy { it.epochDay }
    var sheet by remember { mutableStateOf<DaySheet?>(null) }

    ExCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { monthText = month.minusMonths(1).toString() }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month", tint = c.text)
            }
            Text(
                month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.UK)),
                style = Ex.type.title,
                color = c.text,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            val atCurrent = month >= YearMonth.from(today)
            IconButton(onClick = { monthText = month.plusMonths(1).toString() }, enabled = !atCurrent) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month", tint = if (atCurrent) c.outline else c.text)
            }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Text(it, style = Ex.type.bodySmall, color = c.textMuted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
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
                                    onClick = {
                                        Haptics.tick(view)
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
private fun DayCell(day: Int, trained: Boolean, isToday: Boolean, future: Boolean, onClick: () -> Unit) {
    val c = Ex.colors
    Box(
        Modifier
            .padding(3.dp)
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(CircleShape)
            .background(if (trained) c.accent else androidx.compose.ui.graphics.Color.Transparent)
            .then(if (isToday && !trained) Modifier.border(2.dp, c.accent, CircleShape) else Modifier)
            .clickable(enabled = !future, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "$day",
            style = Ex.type.bodySmall,
            color = when {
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
