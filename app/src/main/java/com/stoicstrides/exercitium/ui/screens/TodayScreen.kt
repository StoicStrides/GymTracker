package com.stoicstrides.exercitium.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.data.settings.backupDue
import com.stoicstrides.exercitium.ui.GymViewModel
import com.stoicstrides.exercitium.ui.components.ButtonKind
import com.stoicstrides.exercitium.ui.components.ExButton
import com.stoicstrides.exercitium.ui.components.ExCard
import com.stoicstrides.exercitium.ui.components.MutedText
import com.stoicstrides.exercitium.ui.components.ScreenHeader
import com.stoicstrides.exercitium.ui.theme.Ex
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TodayScreen(
    settings: AppSettings,
    gymVm: GymViewModel,
    onBackup: () -> Unit,
    onOpenWorkout: (Long) -> Unit,
) {
    val today = remember { LocalDate.now() }
    val active by gymVm.activeWorkout.collectAsStateWithLifecycle()
    val routines by gymVm.routines.collectAsStateWithLifecycle()
    val recent by gymVm.recentWorkouts.collectAsStateWithLifecycle()
    val c = Ex.colors

    ScreenColumn {
        ScreenHeader("Today", today.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK)))
        BackupReminder(settings = settings, onBackup = onBackup)

        val current = active
        if (current != null) {
            ExCard(title = "Workout in progress") {
                val started = Instant.ofEpochMilli(current.startedAt).atZone(ZoneId.systemDefault())
                MutedText("${current.routineName ?: "Workout"} · started ${started.format(DateTimeFormatter.ofPattern("HH:mm", Locale.UK))}")
                ExButton(
                    "Resume",
                    onClick = { onOpenWorkout(current.id) },
                    icon = Icons.Filled.PlayArrow,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            ExCard(title = "Start a workout") {
                if (routines.isEmpty()) {
                    MutedText("Make a routine in the Routines tab, or start an empty workout and add exercises as you go.")
                }
                routines.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.routine.name, style = Ex.type.body, color = c.text)
                            MutedText("${r.exerciseCount} ${if (r.exerciseCount == 1) "exercise" else "exercises"}")
                        }
                        ExButton(
                            "Start",
                            enabled = r.exerciseCount > 0,
                            onClick = { gymVm.startWorkout(r.routine.id, settings.gymWeightUnit, onOpenWorkout) },
                        )
                    }
                }
                ExButton(
                    "Empty workout",
                    onClick = { gymVm.startWorkout(null, settings.gymWeightUnit, onOpenWorkout) },
                    kind = ButtonKind.Secondary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        ExCard(title = "Recent workouts") {
            if (recent.isEmpty()) MutedText("Finished workouts appear here. Tap one to see or edit it.")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                recent.forEach { s ->
                    val date = LocalDate.ofEpochDay(s.workout.epochDay)
                    ListRow(
                        title = s.workout.routineName ?: "Workout",
                        subtitle = date.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)) +
                            " · ${s.setCount} ${if (s.setCount == 1) "set" else "sets"}",
                        onClick = { onOpenWorkout(s.workout.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun BackupReminder(settings: AppSettings, onBackup: () -> Unit) {
    val due = remember(settings) { settings.backupDue(System.currentTimeMillis()) }
    AnimatedVisibility(
        visible = due,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        ExCard(title = "Time for a backup") {
            MutedText(describeLastBackup(settings.lastBackupAtMillis))
            ExButton("Back up now", onClick = onBackup, modifier = Modifier.fillMaxWidth())
        }
    }
}
