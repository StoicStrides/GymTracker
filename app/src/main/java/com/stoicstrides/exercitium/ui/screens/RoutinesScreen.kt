package com.stoicstrides.exercitium.ui.screens

import androidx.compose.runtime.Composable
import com.stoicstrides.exercitium.ui.components.ExCard
import com.stoicstrides.exercitium.ui.components.MutedText
import com.stoicstrides.exercitium.ui.components.ScreenHeader

@Composable
fun RoutinesScreen() {
    ScreenColumn {
        ScreenHeader("Routines", "Your own exercises and routines")
        ExCard(title = "Coming in stage 2") {
            MutedText(
                "Create exercises (weight and reps, reps only, time, or distance and time), " +
                    "group them into routines such as leg day, then start a workout from one.",
            )
        }
    }
}
