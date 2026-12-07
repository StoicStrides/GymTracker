package com.stoicstrides.exercitium.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.data.settings.backupDue
import com.stoicstrides.exercitium.domain.units.GymWeightUnit
import com.stoicstrides.exercitium.domain.units.Units
import com.stoicstrides.exercitium.ui.components.ButtonKind
import com.stoicstrides.exercitium.ui.components.ExButton
import com.stoicstrides.exercitium.ui.components.ExCard
import com.stoicstrides.exercitium.ui.components.MutedText
import com.stoicstrides.exercitium.ui.components.NumberEntryDialog
import com.stoicstrides.exercitium.ui.components.NumberStepper
import com.stoicstrides.exercitium.ui.components.ScreenHeader
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.Haptics
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TodayScreen(settings: AppSettings, onBackup: () -> Unit) {
    val today = remember { LocalDate.now() }
    ScreenColumn {
        ScreenHeader("Today", today.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK)))
        BackupReminder(settings = settings, onBackup = onBackup)
        ExCard(title = "Workouts") {
            MutedText(
                "Starting a workout from a routine arrives in stage 2. " +
                    "Until then, try the controls below and say how they feel on each phone.",
            )
        }
        FeelCheckCard(unit = settings.gymWeightUnit)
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

private data class DemoSet(val id: Int, val number: Int, val kg: Double, val reps: Int)

private enum class Editing { WEIGHT, REPS }

/** A sandbox for tuning steppers, number entry, press feel, haptics and the set-row spring. */
@Composable
private fun FeelCheckCard(unit: GymWeightUnit) {
    val view = LocalView.current
    var kg by rememberSaveable { mutableDoubleStateOf(20.0) }
    var reps by rememberSaveable { mutableIntStateOf(8) }
    var editing by remember { mutableStateOf<Editing?>(null) }
    val sets = remember { mutableStateListOf<DemoSet>() }
    var nextId by remember { mutableIntStateOf(0) }
    var setCount by remember { mutableIntStateOf(0) }

    ExCard(title = "Feel check") {
        MutedText("A preview of the set controls. Hold + or − to repeat. Tap a number to type it.")
        NumberStepper(
            value = Units.gymValue(kg, unit),
            text = Units.formatGymNumber(kg, unit),
            unit = Units.gymSymbol(unit),
            label = "Weight",
            onStep = { d -> kg = Units.stepGymWeight(kg, unit, Units.defaultGymStep(unit), d) },
            onTapValue = { editing = Editing.WEIGHT },
        )
        NumberStepper(
            value = reps.toDouble(),
            text = reps.toString(),
            unit = "reps",
            label = "Reps",
            onStep = { d -> reps = (reps + d).coerceIn(0, 999) },
            onTapValue = { editing = Editing.REPS },
        )
        ExButton(
            text = "Tick set",
            icon = Icons.Filled.Check,
            haptic = Haptics::confirm,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                setCount += 1
                sets.add(0, DemoSet(nextId++, setCount, kg, reps))
                if (sets.size > 4) sets.removeAt(sets.lastIndex)
            },
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            sets.forEach { s ->
                key(s.id) { DemoSetRow(s, unit) }
            }
        }
        if (sets.isNotEmpty()) {
            ExButton(
                text = "Clear",
                kind = ButtonKind.Quiet,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    sets.clear()
                    setCount = 0
                },
            )
        }
    }

    when (editing) {
        Editing.WEIGHT -> NumberEntryDialog(
            title = "Weight",
            initial = Units.formatGymNumber(kg, unit),
            suffix = Units.gymSymbol(unit),
            onDismiss = { editing = null },
            onConfirm = { v ->
                kg = Units.gymValueToKg(v, unit)
                editing = null
            },
        )
        Editing.REPS -> NumberEntryDialog(
            title = "Reps",
            initial = reps.toString(),
            suffix = "reps",
            wholeNumbersOnly = true,
            onDismiss = { editing = null },
            onConfirm = { v ->
                reps = v.toInt().coerceIn(0, 999)
                editing = null
            },
        )
        null -> Unit
    }
}

@Composable
private fun DemoSetRow(set: DemoSet, unit: GymWeightUnit) {
    val c = Ex.colors
    val reduced = Ex.reducedMotion
    val appear = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        appear.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 420f))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val v = appear.value
                scaleX = 0.85f + 0.15f * v
                scaleY = 0.85f + 0.15f * v
                alpha = v.coerceIn(0f, 1f)
                translationY = (1f - v) * -18.dp.toPx()
            }
            .clip(RoundedCornerShape(12.dp))
            .background(c.accentSoft)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Set ${set.number}", style = Ex.type.label, color = c.textMuted)
        Spacer(Modifier.weight(1f))
        Text(
            "${Units.formatGymWeight(set.kg, unit)} × ${set.reps}",
            style = Ex.type.body,
            color = c.text,
        )
    }
}
