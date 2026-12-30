package com.stoicstrides.exercitium.ui.screens

import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Alignment
import com.stoicstrides.exercitium.ui.theme.Buzz
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.stoicstrides.exercitium.ui.glass.Pane
import com.stoicstrides.exercitium.ui.glass.plate
import com.stoicstrides.exercitium.data.settings.CandyPattern
import com.stoicstrides.exercitium.ui.theme.rememberPatternBrush
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.stoicstrides.exercitium.ExercitiumApp
import com.stoicstrides.exercitium.domain.units.Units
import com.stoicstrides.exercitium.timers.CountdownKind
import com.stoicstrides.exercitium.ui.LocalRequestNotifications
import com.stoicstrides.exercitium.ui.components.DurationEntryDialog
import com.stoicstrides.exercitium.ui.components.NumberStepper
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.stoicstrides.exercitium.BuildConfig
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.data.settings.BackupReminder
import com.stoicstrides.exercitium.data.settings.DarkModePref
import com.stoicstrides.exercitium.data.settings.ThemeFamily
import com.stoicstrides.exercitium.domain.units.BodyWeightUnit
import com.stoicstrides.exercitium.domain.units.DistanceUnit
import com.stoicstrides.exercitium.domain.units.GymWeightUnit
import com.stoicstrides.exercitium.ui.components.ButtonKind
import com.stoicstrides.exercitium.ui.components.ExButton
import com.stoicstrides.exercitium.ui.components.ExCard
import com.stoicstrides.exercitium.ui.components.FieldLabel
import com.stoicstrides.exercitium.ui.components.MutedText
import com.stoicstrides.exercitium.ui.components.ScreenHeader
import com.stoicstrides.exercitium.ui.components.SegmentedChoice
import com.stoicstrides.exercitium.ui.theme.Ex

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onOpenColours: () -> Unit,
    /** When a restore last replaced everything, if it can still be undone. */
    undoFrom: Long?,
    onUndoRestore: () -> Unit,
) {
    ScreenColumn {
        ScreenHeader("Settings", "This phone only")

        ExCard(title = "Appearance") {
            FieldLabel("Theme")
            ThemeGrid(settings, onChange)
            GlassRow(settings.glass) { v -> onChange { it.copy(glass = v) } }
            FieldLabel("Mode")
            if (settings.ready != null) {
                MutedText("${settings.themeName} is always ${if (settings.ready.dark) "dark" else "light"}.")
            } else {
                SegmentedChoice(
                    options = DarkModePref.entries,
                    current = settings.darkMode,
                    label = {
                        when (it) {
                            DarkModePref.SYSTEM -> "Phone"
                            DarkModePref.LIGHT -> "Light"
                            DarkModePref.DARK -> "Dark"
                        }
                    },
                    onSelect = { v -> onChange { it.copy(darkMode = v) } },
                )
                MutedText("Phone follows the phone's own light or dark setting.")
            }
            androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Colours", style = Ex.type.body, color = Ex.colors.text, modifier = Modifier.weight(1f))
                ExButton("Change", onClick = onOpenColours, kind = ButtonKind.Quiet)
            }
            MutedText("Background, text, icons, accent and more, and the theme's name. Each theme and mode keeps its own colours.")
            if (settings.themeFamily == ThemeFamily.CANDY_PINK) {
                FieldLabel("Pattern")
                PatternGrid(settings.pattern()) { p -> onChange { it.withPattern(p) } }
            }
        }

        ExCard(title = "Units") {
            FieldLabel("Body weight")
            SegmentedChoice(
                options = BodyWeightUnit.entries,
                current = settings.bodyWeightUnit,
                label = {
                    when (it) {
                        BodyWeightUnit.STONE_POUNDS -> "st & lb"
                        BodyWeightUnit.KILOGRAMS -> "kg"
                    }
                },
                onSelect = { v -> onChange { it.copy(bodyWeightUnit = v) } },
            )
            FieldLabel("Gym weights")
            SegmentedChoice(
                options = GymWeightUnit.entries,
                current = settings.gymWeightUnit,
                label = {
                    when (it) {
                        GymWeightUnit.KILOGRAMS -> "kg"
                        GymWeightUnit.POUNDS -> "lb"
                    }
                },
                onSelect = { v -> onChange { it.copy(gymWeightUnit = v) } },
            )
            FieldLabel("Usual weight chooser")
            PickerChoice(settings.weightPicker) { v -> onChange { it.copy(weightPicker = v) } }
            MutedText("Any exercise can have its own, from its ⋮ menu during a workout.")
            WeightStepsField(settings, onChange)
            FieldLabel("Distance")
            SegmentedChoice(
                options = DistanceUnit.entries,
                current = settings.distanceUnit,
                label = {
                    when (it) {
                        DistanceUnit.KILOMETRES -> "km"
                        DistanceUnit.MILES -> "miles"
                    }
                },
                onSelect = { v -> onChange { it.copy(distanceUnit = v) } },
            )
            MutedText("Everything is stored in kg, metres and seconds, so switching never changes your history.")
        }

        TimersCard(settings, onChange)
        ExCard(title = "Effects and vibration") {
            EffectSwitches(settings, onChange, celebrations = false)
            VibrationChoice(settings, onChange)
            MutedText("Vibration also follows the phone's own touch-vibration setting. Timer alerts are separate.")
        }
        CelebrationsCard(settings, onChange)
        LockScreenCard(settings, onChange)

        ExCard(title = "Backup") {
            Text(describeLastBackup(settings.lastBackupAtMillis), style = Ex.type.body, color = Ex.colors.text)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ExButton("Back up now", onClick = onBackup, modifier = Modifier.weight(1f))
                ExButton("Restore", onClick = onRestore, kind = ButtonKind.Secondary, modifier = Modifier.weight(1f))
            }
            MutedText(
                "Saves one file you choose where to keep, such as Downloads or a USB stick. " +
                    "Restoring replaces everything on this phone.",
            )
            if (undoFrom != null) {
                ExButton("Undo the restore made ${formatBackupDate(undoFrom)}", onClick = onUndoRestore, kind = ButtonKind.Quiet, modifier = Modifier.fillMaxWidth())
            }
            FieldLabel("Reminder")
            SegmentedChoice(
                options = BackupReminder.entries,
                current = settings.backupReminder,
                label = {
                    when (it) {
                        BackupReminder.OFF -> "Off"
                        BackupReminder.WEEKLY -> "Weekly"
                        BackupReminder.MONTHLY -> "Monthly"
                    }
                },
                onSelect = { v -> onChange { it.copy(backupReminder = v) } },
            )
            MutedText("A quiet note on the Today tab when a backup is due. No notifications.")
        }

        ExCard(title = "About") {
            Text("Exercitium ${BuildConfig.VERSION_NAME}", style = Ex.type.body, color = Ex.colors.text)
            MutedText("Works fully offline. The app has no internet permission, no accounts and no analytics.")
            MutedText("Fonts: EB Garamond, Fredoka, Jost and Quicksand, all under the SIL Open Font Licence.")
        }
    }
}

@Composable
private fun TimersCard(settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit) {
    val context = LocalContext.current
    val timers = (context.applicationContext as ExercitiumApp).container.timers
    val requestNotifications = LocalRequestNotifications.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var notificationsOn by remember { mutableStateOf(timers.notifications.canNotify()) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) notificationsOn = timers.notifications.canNotify()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    var editingRest by remember { mutableStateOf(false) }

    ExCard(title = "Timers") {
        FieldLabel("Rest length")
        NumberStepper(
            value = settings.restSeconds.toDouble(),
            text = Units.formatDuration(settings.restSeconds),
            unit = "min:sec",
            onStep = { d -> onChange { it.copy(restSeconds = (it.restSeconds + 15 * d).coerceIn(15, 900)) } },
            onTapValue = { editingRest = true },
        )
        FieldLabel("Start rest when a set is ticked")
        SegmentedChoice(
            options = listOf(true, false),
            current = settings.autoRest,
            label = { if (it) "On" else "Off" },
            onSelect = { v -> onChange { it.copy(autoRest = v) } },
        )
        FieldLabel("Count-in before a set's timer")
        SegmentedChoice(
            options = listOf(0, 1, 2, 3, 5),
            current = settings.countInSeconds,
            label = { if (it == 0) "Off" else "$it s" },
            onSelect = { v -> onChange { it.copy(countInSeconds = v) } },
        )
        FieldLabel("Taken off when you tap Stop")
        SegmentedChoice(
            options = listOf(0, 1, 2, 3, 4),
            current = settings.stopOffsetSeconds,
            label = { if (it == 0) "None" else "$it s" },
            onSelect = { v -> onChange { it.copy(stopOffsetSeconds = v) } },
        )
        MutedText("Covers putting the weight down and picking up the phone.")
        FieldLabel("Go straight into the next set after rest")
        SegmentedChoice(
            options = listOf(true, false),
            current = settings.autoNextSet,
            label = { if (it) "On" else "Off" },
            onSelect = { v -> onChange { it.copy(autoNextSet = v) } },
        )
        FieldLabel("Alert")
        SegmentedChoice(
            options = listOf(true, false),
            current = settings.timerSound,
            label = { if (it) "Sound and vibrate" else "Vibrate only" },
            onSelect = { v -> onChange { it.copy(timerSound = v) } },
        )
        if (!notificationsOn) {
            Text(
                "Notifications are off, so timers can't alert you with the screen locked.",
                style = Ex.type.body,
                color = Ex.colors.danger,
            )
            ExButton("Allow notifications", onClick = {
                requestNotifications()
                openAppSettings(context)
            }, modifier = Modifier.fillMaxWidth())
        }
        ExButton(
            "Test alert in 10 seconds",
            onClick = {
                requestNotifications()
                timers.startCountdown(CountdownKind.CUSTOM, "Test", 10)
            },
            kind = ButtonKind.Secondary,
            modifier = Modifier.fillMaxWidth(),
        )
        MutedText(
            "Start the test, lock the phone and wait. If nothing happens, set Exercitium's battery use " +
                "to Unrestricted (Samsung) or allow background activity (Oppo) in its app settings.",
        )
        ExButton("Open app settings", onClick = { openAppSettings(context) }, kind = ButtonKind.Quiet)
    }

    if (editingRest) {
        DurationEntryDialog(
            title = "Rest length",
            initialSeconds = settings.restSeconds,
            onDismiss = { editingRest = false },
            onConfirm = { secs ->
                editingRest = false
                onChange { it.copy(restSeconds = secs.coerceIn(5, 3600)) }
            },
        )
    }
}

private fun openAppSettings(context: Context) {
    val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        .setData(Uri.fromParts("package", context.packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PatternGrid(current: CandyPattern, onPick: (CandyPattern) -> Unit) {
    val c = Ex.colors
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CandyPattern.entries.forEach { p ->
            val brush = rememberPatternBrush(p)
            val selected = p == current
            androidx.compose.foundation.layout.Column(
                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable {
                        com.stoicstrides.exercitium.ui.theme.Haptics.tick(view)
                        onPick(p)
                    }
                    .padding(4.dp),
            ) {
                androidx.compose.foundation.layout.Box(
                    Modifier
                        .size(62.dp)
                        .plate(RoundedCornerShape(14.dp), c.background, Pane.WELL)
                        .background(brush)
                        .border(if (selected) 3.dp else 1.dp, if (selected) c.selection else c.outline, RoundedCornerShape(14.dp)),
                )
                Text(p.label, style = Ex.type.bodySmall, color = if (selected) c.text else c.textMuted)
            }
        }
    }
}

/** Each theme shown in its own colours and lettering. */
@Composable
private fun ThemeGrid(settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit) {
    val dark = Ex.colors.isDark
    androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val themes = remember(settings.copy(ready = null, themeFamily = ThemeFamily.DARK_ACADEMIA)) { ThemeFamily.entries.map { settings.wearing(it) } + com.stoicstrides.exercitium.data.settings.ReadyTheme.entries.map { settings.wearing(it) } }
        themes.chunked(2).forEach { pair ->
            androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { f ->
                    val t = remember(f, dark) { com.stoicstrides.exercitium.ui.theme.ThemeColors.resolve(f, f.isDark(dark)) }
                    val on = f.themeKey == settings.themeKey
                    val shape = RoundedCornerShape(16.dp)
                    androidx.compose.foundation.layout.Row(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 60.dp)
                            .clip(shape)
                            .background(t.background)
                            .border(if (on) 2.5.dp else 1.dp, if (on) Ex.colors.accent else t.outline, shape)
                            .selectable(selected = on, role = androidx.compose.ui.semantics.Role.RadioButton) {
                                com.stoicstrides.exercitium.ui.theme.Buzz.firm()
                                onChange { s -> f.ready?.let { s.wearing(it) } ?: s.wearing(f.themeFamily) }
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        androidx.compose.foundation.layout.Box(Modifier.size(16.dp).background(t.accent, androidx.compose.foundation.shape.CircleShape).padding(start = 9.dp, top = 9.dp).background(t.selection, androidx.compose.foundation.shape.CircleShape))
                        Text(f.themeName, style = remember(f.themeFamily) { com.stoicstrides.exercitium.ui.theme.typeFor(f.themeFamily) }.label, color = t.text)
                    }
                }
            }
        }
    }
}

@Composable
private fun WeightStepsField(settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit) {
    val current = settings.weightStepsKg.joinToString(", ") { Units.formatNumber(it, 2) }
    var text by remember(current) { mutableStateOf(current) }
    val parts = text.split(',', ' ', ';').filter { it.isNotBlank() }
    val parsed = parts.map { Units.parseDecimal(it) }
    val valid = parsed.all { it != null && it > 0 }
    FieldLabel("Weight steps (kg)")
    androidx.compose.material3.OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        isError = !valid,
        textStyle = Ex.type.body.copy(color = Ex.colors.text),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Weight steps in kilograms" },
    )
    MutedText("+ and \u2212 move between these weights, like a machine's stack. Outside them, steps of 2.5 kg (5 lb). Empty means plain steps.")
    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (valid && text != current) {
            ExButton("Save steps", onClick = {
                val steps = parsed.filterNotNull().distinct().sorted()
                onChange { it.copy(weightStepsKg = steps) }
            })
        }
        if (settings.weightStepsKg != com.stoicstrides.exercitium.data.settings.MATRIX_STACK_KG) {
            ExButton("Use Matrix stack", onClick = {
                onChange { it.copy(weightStepsKg = com.stoicstrides.exercitium.data.settings.MATRIX_STACK_KG) }
            }, kind = ButtonKind.Quiet)
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun CelebrationsCard(settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit) {
    val context = LocalContext.current
    val bus = (context.applicationContext as ExercitiumApp).container.timers.celebrations
    val styles = com.stoicstrides.exercitium.data.settings.CelebrationStyle.entries.filter { it.suits(settings.themeFamily) }
    ExCard(title = "Celebrations") {
        MutedText(if (settings.effects) "Each theme keeps its own choices. Off shows a short message instead." else "All effects are off, so a short message shows instead.")
        FieldLabel("New personal best")
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            styles.filter { it.forRecord }.forEach { st ->
                ExButton(st.label, onClick = {
                    onChange { it.withPbStyle(st) }
                }, kind = if (settings.pbStyle() == st) ButtonKind.Primary else ButtonKind.Secondary)
            }
        }
        ExButton("Preview", onClick = {
            bus.record(
                com.stoicstrides.exercitium.data.db.Exercise(name = "Example", type = com.stoicstrides.exercitium.data.db.ExerciseType.WEIGHT_REPS),
                com.stoicstrides.exercitium.data.db.WorkoutSet(weightKg = 40.0, reps = 10),
            )
        }, kind = ButtonKind.Quiet)
        FieldLabel("Routine complete")
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            styles.filter { it.forFinish }.forEach { st ->
                ExButton(st.label, onClick = {
                    onChange { it.withFinishStyle(st) }
                }, kind = if (settings.finishStyle() == st) ButtonKind.Primary else ButtonKind.Secondary)
            }
        }
        ExButton("Preview", onClick = { bus.finished("Example routine", 18, 52, volumeKg = 4260.0, exercises = 6) }, kind = ButtonKind.Quiet)
    }
}

@Composable
private fun LockScreenCard(settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit) {
    ExCard(title = "Lock screen") {
        FieldLabel("Show the workout over the lock screen")
        SegmentedChoice(
            options = listOf(true, false),
            current = settings.showOnLockScreen,
            label = { if (it) "On" else "Off" },
            onSelect = { v -> onChange { it.copy(showOnLockScreen = v) } },
        )
        MutedText(
            "During a workout, pressing power shows the set screen without unlocking. Only the workout is " +
                "shown; Back returns to the lock screen. The rest of the app needs unlocking.",
        )
        MutedText(
            "Timers also appear as a Live Update (Samsung's Now Bar, the status bar chip) with buttons, and " +
                "stay visible even when your lock screen hides notification content.",
        )
    }
}

/** Everything made of glass, in either theme. Older phones can't draw it, and say so. */
@Composable
private fun GlassRow(on: Boolean, onChange: (Boolean) -> Unit) {
    val possible = com.stoicstrides.exercitium.ui.glass.glassPossible
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .toggleable(value = on && possible, enabled = possible, role = Role.Switch) {
                Buzz.firm()
                onChange(it)
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Liquid glass", style = Ex.type.body, color = Ex.colors.text)
            if (!possible) MutedText("Needs Android 13 or later")
        }
        com.stoicstrides.exercitium.ui.glass.Switch(checked = on && possible, onCheckedChange = null, enabled = possible)
    }
}
