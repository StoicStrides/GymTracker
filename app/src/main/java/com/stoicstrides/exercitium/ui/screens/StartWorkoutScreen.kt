package com.stoicstrides.exercitium.ui.screens

import com.stoicstrides.exercitium.ui.glass.fade
import com.stoicstrides.exercitium.ui.glass.LocalGlass
import com.stoicstrides.exercitium.ui.glass.Pane
import com.stoicstrides.exercitium.ui.glass.plate
import com.stoicstrides.exercitium.ui.components.riseIn
import com.stoicstrides.exercitium.ui.theme.screenBackground
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.ui.GymViewModel
import com.stoicstrides.exercitium.ui.components.ButtonKind
import com.stoicstrides.exercitium.ui.components.ExButton
import com.stoicstrides.exercitium.ui.components.MutedText
import com.stoicstrides.exercitium.ui.components.TopBar
import com.stoicstrides.exercitium.ui.components.rememberPressScale
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.Haptics

/** "What are we working out today?": one big button per routine. */
@Composable
fun StartWorkoutScreen(
    settings: AppSettings,
    gymVm: GymViewModel,
    onClose: () -> Unit,
    onOpenWorkout: (Long) -> Unit,
    onNewRoutine: () -> Unit,
) {
    val routines by gymVm.routines.collectAsStateWithLifecycle()
    val c = Ex.colors
    Column(Modifier.fillMaxSize().screenBackground()) {
        TopBar(title = "", onBack = onClose)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "q") {
                Text(
                    "What are we working out today?",
                    style = Ex.type.display.copy(fontSize = 32.sp, lineHeight = 38.sp),
                    color = c.text,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            if (routines.isEmpty()) {
                item(key = "none") { MutedText("No routines yet. Make one first, or start empty and add exercises as you go.") }
            }
            itemsIndexed(routines, key = { _, r -> r.routine.id }) { i, r ->
                RoutineChoice(
                    modifier = Modifier.riseIn(i),
                    name = r.routine.name,
                    detail = "${r.exerciseCount} ${if (r.exerciseCount == 1) "exercise" else "exercises"}",
                    enabled = r.exerciseCount > 0,
                    onClick = { gymVm.startWorkout(r.routine.id, settings.gymWeightUnit, onOpenWorkout) },
                )
            }
            item(key = "empty") {
                ExButton(
                    "Empty workout",
                    onClick = { gymVm.startWorkout(null, settings.gymWeightUnit, onOpenWorkout) },
                    kind = ButtonKind.Secondary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "new") {
                ExButton("New routine", onClick = onNewRoutine, kind = ButtonKind.Quiet, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun RoutineChoice(name: String, detail: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Ex.colors
    val view = LocalView.current
    val interaction = remember { MutableInteractionSource() }
    val scale by rememberPressScale(interaction, 0.97f)
    val shape = Ex.shapes.card
    val glassy = LocalGlass.current != null
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(min = 84.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                fade(if (enabled) 1f else 0.5f, glassy)
            }
            .plate(shape, c.surface, Pane.CARD, c.outline, Ex.shapes.cardBorder)
            .clickable(interactionSource = interaction, indication = ripple(), enabled = enabled, role = Role.Button) {
                Haptics.press(view)
                onClick()
            }
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(name, style = Ex.type.title, color = c.text)
        MutedText(if (enabled) detail else "No exercises yet")
    }
}
