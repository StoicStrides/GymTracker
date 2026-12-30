package com.stoicstrides.exercitium.ui.components

import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.stoicstrides.exercitium.ui.glass.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.Palettes

/**
 * Pick a colour: drag in the square (richness and brightness) and along the hue bar,
 * or type a hex code. "Theme colour" goes back to the theme's own.
 */
@Composable
fun ColorPickerDialog(
    title: String,
    initial: Color,
    themeDefault: Color,
    onDismiss: () -> Unit,
    onPick: (String?) -> Unit,
) {
    val start = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toArgb(), it) } }
    var hue by remember { mutableFloatStateOf(start[0]) }
    var sat by remember { mutableFloatStateOf(start[1]) }
    var value by remember { mutableFloatStateOf(start[2]) }
    val current = Color.hsv(hue, sat, value)
    var hexText by remember { mutableStateOf(Palettes.toHex(initial)) }
    // The code stands exactly as it is until something's dragged, since working it out from the square can be one off.
    var typing by remember { mutableStateOf(true) }
    val shownHex = if (typing) hexText else Palettes.toHex(current)
    val hexValid = Palettes.parseHex(shownHex) != null
    val c = Ex.colors

    fun setFrom(color: Color) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color.toArgb(), hsv)
        hue = hsv[0]
        sat = hsv[1]
        value = hsv[2]
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceRaised,
        title = { Text(title, style = Ex.type.title, color = c.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // Saturation (left to right) and brightness (bottom to top) for the current hue.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.4f)
                        .clip(RoundedCornerShape(12.dp))
                        .pointerInput(Unit) {
                            fun update(o: Offset) {
                                typing = false
                                sat = (o.x / size.width).coerceIn(0f, 1f)
                                value = 1f - (o.y / size.height).coerceIn(0f, 1f)
                            }
                            detectTapGestures { update(it) }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                typing = false
                                sat = (change.position.x / size.width).coerceIn(0f, 1f)
                                value = 1f - (change.position.y / size.height).coerceIn(0f, 1f)
                            }
                        },
                ) {
                    Canvas(Modifier.matchParentSize()) {
                        drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue, 1f, 1f))))
                        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                        val p = Offset(sat * size.width, (1f - value) * size.height)
                        drawCircle(Color.White, radius = 11.dp.toPx(), center = p, style = Stroke(3.dp.toPx()))
                        drawCircle(Color.Black.copy(alpha = 0.4f), radius = 13.dp.toPx(), center = p, style = Stroke(1.dp.toPx()))
                    }
                }
                // Hue
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .pointerInput(Unit) {
                            detectTapGestures {
                                typing = false
                                hue = (it.x / size.width).coerceIn(0f, 1f) * 360f
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                typing = false
                                hue = (change.position.x / size.width).coerceIn(0f, 1f) * 360f
                            }
                        },
                ) {
                    Canvas(Modifier.matchParentSize()) {
                        drawRect(Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) }))
                        val x = hue / 360f * size.width
                        drawCircle(Color.White, radius = 11.dp.toPx(), center = Offset(x, size.height / 2), style = Stroke(3.dp.toPx()))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Palettes.parseHex(shownHex) ?: current)
                            .border(2.dp, c.outline, CircleShape),
                    )
                    OutlinedTextField(
                        value = shownHex,
                        onValueChange = {
                            typing = true
                            hexText = it
                            Palettes.parseHex(it)?.let { col ->
                                setFrom(col)
                            }
                        },
                        label = { Text("Hex code") },
                        singleLine = true,
                        isError = !hexValid,
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { Palettes.parseHex(shownHex)?.let { onPick(Palettes.toHex(it)) } }),
                        textStyle = Ex.type.body.copy(fontFamily = FontFamily.Monospace, color = c.text),
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(themeDefault, Color(0xFF7B4DFF), Color(0xFFE8337A), Color(0xFF2E9E8F), Color(0xFFE0A030), Color(0xFF3D7BD9)).forEach { preset ->
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(preset)
                                .border(1.dp, c.outline, CircleShape)
                                .clickable {
                                    typing = true
                                    hexText = Palettes.toHex(preset)
                                    setFrom(preset)
                                },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = hexValid, onClick = { onPick(Palettes.parseHex(shownHex)?.let { Palettes.toHex(it) }) }) {
                Text("Use this", style = Ex.type.label)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onPick(null) }) { Text("Theme colour", style = Ex.type.label) }
                TextButton(onClick = onDismiss) { Text("Cancel", style = Ex.type.label) }
            }
        },
    )
}
