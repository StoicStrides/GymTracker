package com.stoicstrides.exercitium.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.domain.units.BodyWeightUnit
import com.stoicstrides.exercitium.domain.units.Units
import com.stoicstrides.exercitium.ui.components.ExCard
import com.stoicstrides.exercitium.ui.components.MutedText
import com.stoicstrides.exercitium.ui.components.NumberEntryDialog
import com.stoicstrides.exercitium.ui.components.RollingNumber
import com.stoicstrides.exercitium.ui.components.ScreenHeader
import com.stoicstrides.exercitium.ui.components.StonePoundsEntryDialog

@Composable
fun BodyScreen(settings: AppSettings) {
    val unit = settings.bodyWeightUnit
    var kg by rememberSaveable { mutableDoubleStateOf(71.0) }
    var editing by remember { mutableStateOf(false) }

    ScreenColumn {
        ScreenHeader("Body", "Weight and gym machine readings")
        ExCard(title = "Unit check") {
            MutedText("Tap the weight to type one. Switch units in Settings: the stored value never changes.")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClickLabel = "Type a weight") { editing = true }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                RollingNumber(value = kg, text = Units.formatBodyWeight(kg, unit))
                MutedText("Stored as ${Units.formatNumber(kg, 3)} kg")
            }
        }
        ExCard(title = "Coming in stage 5") {
            MutedText(
                "Dated, editable entries for weight, muscle %, fat % and hydration (the fields on your " +
                    "result sheet), plus any extra readings you add. Graphs, goals and importing a " +
                    "result sheet photo follow.",
            )
        }
    }

    if (editing) {
        when (unit) {
            BodyWeightUnit.STONE_POUNDS -> StonePoundsEntryDialog(
                title = "Body weight",
                initialKg = kg,
                onDismiss = { editing = false },
                onConfirm = { v ->
                    kg = v
                    editing = false
                },
            )
            BodyWeightUnit.KILOGRAMS -> NumberEntryDialog(
                title = "Body weight",
                initial = Units.formatNumber(kg, 1),
                suffix = "kg",
                onDismiss = { editing = false },
                onConfirm = { v ->
                    kg = v
                    editing = false
                },
            )
        }
    }
}
