package com.stoicstrides.exercitium.ui.screens

import com.stoicstrides.exercitium.ui.glass.fade
import com.stoicstrides.exercitium.ui.glass.LocalGlass
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import com.stoicstrides.exercitium.ui.glass.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.stoicstrides.exercitium.ui.glass.Pane
import com.stoicstrides.exercitium.ui.glass.plate
import com.stoicstrides.exercitium.data.db.ExerciseType
import com.stoicstrides.exercitium.data.db.WeightPicker
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.data.settings.VibrationLevel
import com.stoicstrides.exercitium.domain.SetInfo
import com.stoicstrides.exercitium.domain.units.Units
import com.stoicstrides.exercitium.ui.components.ButtonKind
import com.stoicstrides.exercitium.ui.components.ExButton
import com.stoicstrides.exercitium.ui.components.FieldLabel
import com.stoicstrides.exercitium.ui.components.MutedText
import com.stoicstrides.exercitium.ui.components.SegmentedChoice
import com.stoicstrides.exercitium.ui.theme.Buzz
import com.stoicstrides.exercitium.ui.theme.Ex

internal enum class OptionsSheet { EXERCISE, EFFECTS }

fun WeightPicker.label(): String = when (this) {
    WeightPicker.STACK -> "Stack"
    WeightPicker.DIAL -> "Dial"
    WeightPicker.BUTTONS -> "Buttons"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Ex.colors.surface,
        // Light enough to see the page change behind it.
        scrimColor = Color.Black.copy(alpha = 0.3f),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            content()
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** Everything about the exercise on screen: how its weight is chosen, and what else can be done with it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExerciseOptionsSheet(
    info: SetInfo,
    settings: AppSettings,
    canSwap: Boolean,
    hasPrevious: Boolean,
    /** Weights that were typed in, which can be taken off again. */
    added: List<Double>,
    onRemoveWeight: (Double) -> Unit,
    onPicker: (WeightPicker) -> Unit,
    onEffects: () -> Unit,
    onAction: (MenuAction) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = Ex.colors
    Sheet(onDismiss) {
        Text(info.row.exerciseName, style = Ex.type.title, color = c.text)
        if (info.row.exerciseType == ExerciseType.WEIGHT_REPS) {
            FieldLabel("Weight chooser")
            PickerChoice(info.row.exercisePicker ?: settings.weightPicker, onPicker)
            if (added.isNotEmpty()) {
                FieldLabel("Added weights: tap one to remove it")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    added.forEach { kg ->
                        val name = Units.formatGymWeight(kg, settings.gymWeightUnit)
                        ExButton(name, onClick = { onRemoveWeight(kg) }, icon = Icons.Filled.Close, kind = ButtonKind.Secondary, modifier = Modifier.semantics { contentDescription = "Remove $name" })
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        SheetRow("Choose another exercise") { onAction(MenuAction.ChooseAnother) }
        SheetRow("Skip this exercise") { onAction(MenuAction.Skip) }
        if (canSwap) SheetRow("Swap exercise") { onAction(MenuAction.Swap) }
        SheetRow("Edit name, note or pace") { onAction(MenuAction.Edit) }
        SheetRow("Effects and vibration", onClick = onEffects)
        if (hasPrevious) SheetRow("Delete previous set", c.danger) { onAction(MenuAction.DeletePrevious) }
        SheetRow("Delete this set", c.danger, last = true) { onAction(MenuAction.DeleteSet) }
    }
}

@Composable
internal fun EffectsSheet(settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit, onDismiss: () -> Unit) {
    Sheet(onDismiss) {
        Text("Effects and vibration", style = Ex.type.title, color = Ex.colors.text)
        EffectSwitches(settings, onChange, celebrations = true)
        Spacer(Modifier.height(6.dp))
        VibrationChoice(settings, onChange)
        MutedText("Choose which celebrations play in Settings.")
    }
}

/** One switch for everything, then one for each effect. */
@Composable
internal fun EffectSwitches(settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit, celebrations: Boolean) {
    val on = settings.effects
    EffectRow("All effects", on, strong = true) { v -> onChange { it.copy(effects = v) } }
    if (celebrations) {
        // Off here means a short message instead; the style comes back when it's switched on again.
        val off = com.stoicstrides.exercitium.data.settings.CelebrationStyle.OFF
        EffectRow("Celebrate a personal best", settings.pbStyle() != off, enabled = on) { v -> onChange { it.withPbStyle(if (v) it.usualPbStyle() else off) } }
        EffectRow("Celebrate finishing", settings.finishStyle() != off, enabled = on) { v -> onChange { it.withFinishStyle(if (v) it.usualFinishStyle() else off) } }
    }
    EffectRow("Flare when a set is saved", settings.setFlare ?: settings.copy(effects = true).setFlareOn, enabled = on) { v -> onChange { it.copy(setFlare = v) } }
    EffectRow("Edge light while resting", settings.restLight ?: settings.copy(effects = true).restLightOn, enabled = on) { v -> onChange { it.copy(restLight = v) } }
    EffectRow("Plates lift during a set", settings.platesLift ?: settings.copy(effects = true).platesLiftOn, enabled = on) { v -> onChange { it.copy(platesLift = v) } }
}

@Composable
internal fun VibrationChoice(settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit) {
    FieldLabel("Vibration")
    SegmentedChoice(
        options = VibrationLevel.entries,
        current = settings.vibrationLevel,
        label = { it.label },
        onSelect = { v ->
            onChange { it.copy(vibration = v) }
            // Felt at the strength just chosen.
            Buzz.level = v
            Buzz.save()
        },
    )
}

@Composable
private fun EffectRow(text: String, checked: Boolean, enabled: Boolean = true, strong: Boolean = false, onChange: (Boolean) -> Unit) {
    val c = Ex.colors
    val glassy = LocalGlass.current != null
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .graphicsLayer { fade(if (enabled) 1f else 0.45f, glassy) }
            .toggleable(value = checked, enabled = enabled, role = Role.Switch) {
                Buzz.firm()
                onChange(it)
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = if (strong) Ex.type.label else Ex.type.body, color = c.text, modifier = Modifier.weight(1f))
        com.stoicstrides.exercitium.ui.glass.Switch(checked = checked && enabled, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun SheetRow(text: String, color: Color = Ex.colors.text, last: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button) {
            Buzz.press()
            onClick()
        },
    ) {
        Text(text, style = Ex.type.body, color = color, modifier = Modifier.padding(vertical = 12.dp))
        if (!last) HorizontalDivider(color = Ex.colors.outline.copy(alpha = 0.6f))
    }
}

/** Stack, dial or buttons, each with a small picture. */
@Composable
internal fun PickerChoice(current: WeightPicker, onPick: (WeightPicker) -> Unit) {
    val c = Ex.colors
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        WeightPicker.entries.forEach { p ->
            val on = p == current
            val ink = if (on) c.onAccent else c.text
            Column(
                Modifier
                    .weight(1f)
                    .plate(Ex.shapes.card, if (on) c.accent else c.surfaceRaised, if (on) Pane.ACCENT else Pane.RAISED, if (on) c.accent else c.outline, Ex.shapes.cardBorder)
                    .selectable(selected = on, role = Role.RadioButton) {
                        Buzz.firm()
                        onPick(p)
                    }
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Canvas(Modifier.size(34.dp)) {
                    val s = 2.4.dp.toPx()
                    fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(ink, Offset(x1 * size.width, y1 * size.height), Offset(x2 * size.width, y2 * size.height), s, StrokeCap.Round)
                    when (p) {
                        WeightPicker.STACK -> {
                            line(0.08f, 0.1f, 0.08f, 0.9f)
                            line(0.92f, 0.1f, 0.92f, 0.9f)
                            listOf(0.22f, 0.41f, 0.6f, 0.79f).forEach { line(0.22f, it, 0.78f, it) }
                        }
                        WeightPicker.DIAL -> listOf(0.1f to 0.12f, 0.3f to 0.12f, 0.5f to 0.28f, 0.7f to 0.12f, 0.9f to 0.12f).forEach { (x, h) -> line(x, 0.5f - h, x, 0.5f + h) }
                        WeightPicker.BUTTONS -> {
                            line(0.1f, 0.5f, 0.4f, 0.5f)
                            line(0.6f, 0.5f, 0.9f, 0.5f)
                            line(0.75f, 0.35f, 0.75f, 0.65f)
                        }
                    }
                }
                Text(p.label(), style = Ex.type.label, color = ink)
            }
        }
    }
}
