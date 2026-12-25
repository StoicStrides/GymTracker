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
import androidx.compose.foundation.layout.heightIn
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
    onStartWorkout: () -> Unit,
) {
    val today by gymVm.today.collectAsStateWithLifecycle()
    val active by gymVm.activeWorkout.collectAsStateWithLifecycle()
    val routines by gymVm.routines.collectAsStateWithLifecycle()
    val recent by gymVm.recentWorkouts.collectAsStateWithLifecycle()
    val c = Ex.colors

    ScreenColumn {
        ScreenHeader("Today", today.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK)))
        BackupReminder(settings = settings, today = today, onBackup = onBackup)

        val current = active
        if (current != null) {
            ExCard(title = "Workout in progress") {
                val started = Instant.ofEpochMilli(current.startedAt).atZone(ZoneId.systemDefault())
                val on = if (started.toLocalDate() == today) "HH:mm" else "EEEE d MMMM 'at' HH:mm"
                MutedText("${current.routineName ?: "Workout"} · started ${started.format(DateTimeFormatter.ofPattern(on, Locale.UK))}")
                ExButton(
                    "Resume",
                    onClick = { onOpenWorkout(current.id) },
                    icon = Icons.Filled.PlayArrow,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            ExButton(
                "Start workout",
                onClick = onStartWorkout,
                icon = Icons.Filled.PlayArrow,
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
            )
        }

        CalendarCard(settings = settings, gymVm = gymVm, onOpenWorkout = onOpenWorkout)
    }
}

@Composable
private fun BackupReminder(settings: AppSettings, today: LocalDate, onBackup: () -> Unit) {
    val due = remember(settings, today) { settings.backupDue(System.currentTimeMillis()) }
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
