package com.stoicstrides.exercitium.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
) {
    ScreenColumn {
        ScreenHeader("Settings", "This phone only")

        ExCard(title = "Appearance") {
            FieldLabel("Theme")
            SegmentedChoice(
                options = ThemeFamily.entries,
                current = settings.themeFamily,
                label = {
                    when (it) {
                        ThemeFamily.DARK_ACADEMIA -> "Dark academia"
                        ThemeFamily.CANDY_PINK -> "Candy pink"
                    }
                },
                onSelect = { v -> onChange { it.copy(themeFamily = v) } },
            )
            FieldLabel("Mode")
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
            MutedText("Phone follows the phone's own light or dark setting. The colour picker and patterns arrive in stage 6.")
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
            MutedText("Fonts: EB Garamond and Fredoka, both under the SIL Open Font Licence.")
        }
    }
}
