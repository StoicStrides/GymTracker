package com.stoicstrides.exercitium.ui.screens

import com.stoicstrides.exercitium.ui.glass.forWhite
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import com.stoicstrides.exercitium.ui.glass.LocalGlass
import com.stoicstrides.exercitium.ui.glass.AlertDialog
import com.stoicstrides.exercitium.data.settings.THEME_NAME_MAX
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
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
    val dark = settings.isDark(systemDark)
    val base = remember(settings.themeKey, dark) { ThemeColors.original(settings, dark) }
    val overrides = ThemeColors.overridesFor(settings, dark)
    var editing by remember { mutableStateOf<ColorRole?>(null) }
    // What was picked, not what's on screen: glass strengthens a few colours when it draws them.
    val picked = remember(settings.colorOverrides, settings.accentHex, settings.themeKey, dark) { ThemeColors.resolve(settings, dark) }
    var renaming by remember { mutableStateOf(false) }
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
            subtitle = settings.themeName + if (dark) " · dark" else " · light",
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
                if (settings.ready != null) "Changes show straight away and apply to this theme only."
                else "Changes show straight away and apply to this theme in ${if (dark) "dark" else "light"} mode only. " +
                    "Switch mode in Settings to change the other.",
            )
            // Glass deepens the accent until white reads on it, so it's judged as it's drawn.
            val problems = ThemeColors.readabilityProblems(if (LocalGlass.current != null) c.copy(accent = c.accent.forWhite()) else c)
            if (problems.isNotEmpty()) {
                ExCard(title = "Hard to read") {
                    problems.forEach { Text(it, style = Ex.type.body, color = c.danger) }
                }
            }
            ExCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        MutedText("Theme name")
                        Text(settings.themeName, style = Ex.type.title, color = c.text)
                        if (settings.themeName != settings.themeLabel) MutedText("Was ${settings.themeLabel}")
                    }
                    ExButton("Rename", onClick = { renaming = true }, kind = ButtonKind.Quiet)
                }
                MutedText("The app icon follows your accent and background. It changes to the closest match when you leave the app.")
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
                                .background(picked.get(role))
                                .border(2.dp, c.outline, CircleShape),
                        )
                        Column(Modifier.weight(1f).padding(start = 12.dp, end = 10.dp)) {
                            Text(role.label + if (custom) " •" else "", style = Ex.type.body, color = c.text)
                            MutedText(if (role == ColorRole.ON_ACCENT && LocalGlass.current != null) "Always white while Liquid glass is on" else role.hint)
                        }
                        Text(Palettes.toHex(picked.get(role)), style = Ex.type.bodySmall.copy(fontFamily = FontFamily.Monospace), color = c.textMuted)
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
            title = role.label,
            initial = picked.get(role),
            themeDefault = base.get(role),
            onDismiss = { editing = null },
            onPick = { hex ->
                editing = null
                val k = ThemeColors.key(settings.themeKey, dark, role)
                onChange { s -> s.copy(colorOverrides = if (hex == null) s.colorOverrides - k else s.colorOverrides + (k to hex)) }
            },
        )
    }
    if (renaming) {
        RenameThemeDialog(
            current = settings.themeName,
            original = settings.themeLabel,
            onDismiss = { renaming = false },
            onSave = { name ->
                renaming = false
                onChange { s -> s.withThemeName(name) }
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
                val prefix = ThemeColors.key(settings.themeKey, dark, ColorRole.BACKGROUND).substringBeforeLast('.') + "."
                onChange { s -> s.copy(colorOverrides = s.colorOverrides.filterKeys { !it.startsWith(prefix) }) }
            },
            onDismiss = { confirmReset = false },
        )
    }
}

/** Opens with the name selected, so typing replaces it. */
@Composable
private fun RenameThemeDialog(current: String, original: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var field by remember { mutableStateOf(TextFieldValue(current, TextRange(0, current.length))) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Ex.colors.surfaceRaised,
        title = { Text("Rename theme", style = Ex.type.title, color = Ex.colors.text) },
        text = {
            val focus = remember { FocusRequester() }
            val keyboard = LocalSoftwareKeyboardController.current
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = field,
                    onValueChange = { if (it.text.length <= THEME_NAME_MAX) field = it },
                    singleLine = true,
                    textStyle = Ex.type.body.copy(color = Ex.colors.text),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onSave(field.text) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                MutedText("Leave it empty to go back to $original.")
            }
            LaunchedEffect(Unit) {
                focus.requestFocus()
                keyboard?.show()
            }
        },
        confirmButton = { TextButton(onClick = { onSave(field.text) }) { Text("Save", style = Ex.type.label) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", style = Ex.type.label) } },
    )
}
