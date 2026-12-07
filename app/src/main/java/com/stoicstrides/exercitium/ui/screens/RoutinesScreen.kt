package com.stoicstrides.exercitium.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stoicstrides.exercitium.data.db.Exercise
import com.stoicstrides.exercitium.domain.label
import com.stoicstrides.exercitium.ui.GymViewModel
import com.stoicstrides.exercitium.ui.components.ButtonKind
import com.stoicstrides.exercitium.ui.components.ExButton
import com.stoicstrides.exercitium.ui.components.ExCard
import com.stoicstrides.exercitium.ui.components.MutedText
import com.stoicstrides.exercitium.ui.components.ScreenHeader
import com.stoicstrides.exercitium.ui.theme.Ex

@Composable
fun RoutinesScreen(gymVm: GymViewModel, onOpenRoutine: (Long) -> Unit, onOpenExercise: (Long) -> Unit) {
    val routines by gymVm.routines.collectAsStateWithLifecycle()
    val exercises by gymVm.exercises.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Exercise?>(null) }
    var creating by remember { mutableStateOf(false) }
    val c = Ex.colors

    ScreenColumn {
        ScreenHeader("Routines", "Your own exercises and routines")

        ExCard(title = "Routines") {
            if (routines.isEmpty()) MutedText("No routines yet. Make one such as leg day or chest day.")
            routines.forEach { r ->
                ListRow(
                    title = r.routine.name,
                    subtitle = "${r.exerciseCount} ${if (r.exerciseCount == 1) "exercise" else "exercises"}",
                    onClick = { onOpenRoutine(r.routine.id) },
                )
            }
            ExButton(
                "New routine",
                onClick = { gymVm.createRoutine(onOpenRoutine) },
                icon = Icons.Filled.Add,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        ExCard(title = "Exercises") {
            if (exercises.isEmpty()) MutedText("No exercises yet. Add your own; there's no preloaded list.")
            exercises.forEach { e ->
                ListRow(title = e.name, subtitle = e.type.label(), onClick = { onOpenExercise(e.id) })
            }
            ExButton(
                "New exercise",
                onClick = { creating = true },
                kind = ButtonKind.Secondary,
                icon = Icons.Filled.Add,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (creating) {
        ExerciseEditDialog(
            initial = null,
            typeLocked = false,
            onDismiss = { creating = false },
            onSave = {
                creating = false
                gymVm.saveExercise(it)
            },
        )
    }
    editing?.let { e ->
        val used by produceState<Boolean?>(null, e.id) { value = gymVm.isExerciseUsed(e.id) }
        used?.let { isUsed ->
            ExerciseEditDialog(
                initial = e,
                typeLocked = isUsed,
                onDismiss = { editing = null },
                onSave = {
                    editing = null
                    gymVm.saveExercise(it)
                },
                onRemove = {
                    editing = null
                    gymVm.removeExercise(e.id)
                },
            )
        }
    }
}

@Composable
fun ListRow(title: String, subtitle: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
    ) {
        Text(title, style = Ex.type.body, color = Ex.colors.text)
        if (subtitle != null) MutedText(subtitle)
    }
}
