package com.stoicstrides.exercitium.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.data.settings.DarkModePref
import com.stoicstrides.exercitium.data.settings.ThemeFamily
import com.stoicstrides.exercitium.ui.components.ButtonKind
import com.stoicstrides.exercitium.ui.components.ColorPickerDialog
import com.stoicstrides.exercitium.ui.components.ConfirmDialog
import com.stoicstrides.exercitium.ui.components.ExButton
import com.stoicstrides.exercitium.ui.components.ExCard
import com.stoicstrides.exercitium.ui.components.MutedText
import com.stoicstrides.exercitium.ui.components.TopBar
import com.stoicstrides.exercitium.ui.theme.ColorRole
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.Palettes
import com.stoicstrides.exercitium.ui.theme.ThemeColors
import com.stoicstrides.exercitium.ui.theme.get
import com.stoicstrides.exercitium.ui.theme.screenBackground

/**
 * Every colour, changeable. Changes apply straight away to the theme and mode in use,
 * so light and dark each keep their own colours.
 */
@Composable
fun ColoursScreen(settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit, onClose: () -> Unit) {
    val c = Ex.colors
    val systemDark = isSystemInDarkTheme()
    val dark = when (settings.darkMode) {
        DarkModePref.SYSTEM -> systemDark
        DarkModePref.LIGHT -> false
        DarkModePref.DARK -> true
    }
    val family = settings.themeFamily
    val base = remember(family, dark) { Palettes.of(family, dark) }
    val overrides = ThemeColors.overridesFor(settings, dark)
    var editing by remember { mutableStateOf<ColorRole?>(null) }
    var confirmReset by remember { mutableStateOf(false) }

    // The earlier single accent setting becomes an accent change in every theme and mode.
    LaunchedEffect(settings.accentHex) {
        val hex = settings.accentHex ?: return@LaunchedEffect
        onChange { s ->
            val keys = ThemeFamily.entries.flatMap { f -> listOf(false, true).map { d -> ThemeColors.key(f, d, ColorRole.ACCENT) } }
            s.copy(accentHex = null, colorOverrides = keys.associateWith { hex } + s.colorOverrides)
        }
    }

    Column(Modifier.fillMaxSize().screenBackground()) {
        TopBar(
            title = "Colours",
            subtitle = (if (family == ThemeFamily.CANDY_PINK) "Candy pink" else "Dark academia") + if (dark) " · dark" else " · light",
            onBack = onClose,
        )
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            MutedText(
                "Changes show straight away and apply to this theme in ${if (dark) "dark" else "light"} mode only. " +
                    "Switch mode in Settings to change the other.",
            )
            val problems = ThemeColors.readabilityProblems(c)
            if (problems.isNotEmpty()) {
                ExCard(title = "Hard to read") {
                    problems.forEach { Text(it, style = Ex.type.body, color = c.danger) }
                }
            }
            ExCard {
                ColorRole.entries.forEach { role ->
                    val custom = role in overrides
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { editing = role }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.foundation.layout.Box(
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(c.get(role))
                                .border(2.dp, c.outline, CircleShape),
                        )
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(role.label + if (custom) " •" else "", style = Ex.type.body, color = c.text)
                            MutedText(role.hint)
                        }
                        Text(Palettes.toHex(c.get(role)), style = Ex.type.bodySmall.copy(fontFamily = FontFamily.Monospace), color = c.textMuted)
                    }
                }
                MutedText("• changed from the theme's own colour")
            }
            if (overrides.isNotEmpty()) {
                ExButton("Reset all colours", onClick = { confirmReset = true }, kind = ButtonKind.Quiet, modifier = Modifier.fillMaxWidth())
            }
        }
    }

    editing?.let { role ->
        ColorPickerDialog(
            initial = c.get(role),
            themeDefault = base.get(role),
            onDismiss = { editing = null },
            onPick = { hex ->
                editing = null
                val k = ThemeColors.key(family, dark, role)
                onChange { s -> s.copy(colorOverrides = if (hex == null) s.colorOverrides - k else s.colorOverrides + (k to hex)) }
            },
        )
    }
    if (confirmReset) {
        ConfirmDialog(
            title = "Reset colours?",
            text = "Every colour in this theme's ${if (dark) "dark" else "light"} mode goes back to the original.",
            confirmLabel = "Reset",
            onConfirm = {
                confirmReset = false
                val prefix = ThemeColors.key(family, dark, ColorRole.BACKGROUND).substringBeforeLast('.') + "."
                onChange { s -> s.copy(colorOverrides = s.colorOverrides.filterKeys { !it.startsWith(prefix) }) }
            },
            onDismiss = { confirmReset = false },
        )
    }
}
