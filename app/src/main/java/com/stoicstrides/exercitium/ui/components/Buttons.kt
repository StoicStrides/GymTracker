package com.stoicstrides.exercitium.ui.components

import com.stoicstrides.exercitium.ui.glass.fade
import com.stoicstrides.exercitium.ui.glass.plate
import com.stoicstrides.exercitium.ui.glass.Pane
import com.stoicstrides.exercitium.ui.glass.LocalGlass
import androidx.compose.animation.core.animateFloatAsState
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.stoicstrides.exercitium.data.settings.ThemeFamily
import com.stoicstrides.exercitium.ui.theme.Ex
import com.stoicstrides.exercitium.ui.theme.Haptics
import com.stoicstrides.exercitium.ui.theme.Motion

enum class ButtonKind { Primary, Secondary, Quiet }

/** Scale that dips while pressed and springs back. Flat when reduced motion is on. */
@Composable
fun rememberPressScale(interaction: InteractionSource, pressedScale: Float = 0.94f): State<Float> {
    val pressed by interaction.collectIsPressedAsState()
    val reduced = Ex.reducedMotion
    return animateFloatAsState(
        targetValue = if (pressed && !reduced) 1f - (1f - pressedScale) * Ex.feel.dip else 1f,
        animationSpec = Ex.feel.press,
        label = "pressScale",
    )
}

@Composable
fun ExButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Primary,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    haptic: (View) -> Unit = Haptics::press,
) {
    val interaction = remember { MutableInteractionSource() }
    val scale by rememberPressScale(interaction)
    val view = LocalView.current
    val c = Ex.colors
    val shape = Ex.shapes.button
    val glassy = LocalGlass.current != null
    val candy = Ex.family == ThemeFamily.CANDY_PINK && !glassy
    val glossy = candy && kind == ButtonKind.Primary
    // Candy pink buttons have a chunky edge underneath and sink onto it when pressed.
    val chunky = candy && kind != ButtonKind.Quiet
    val pressDepth = ((1f - scale) / 0.06f).coerceIn(0f, 1f)
    val edgeColour = if (kind == ButtonKind.Primary) c.outline else c.outline.copy(alpha = 0.8f)
    val bg = when (kind) {
        ButtonKind.Primary -> c.accent
        ButtonKind.Secondary -> c.surfaceRaised
        ButtonKind.Quiet -> Color.Transparent
    }
    val fg = when (kind) {
        ButtonKind.Primary -> c.onAccent
        ButtonKind.Secondary -> c.text
        ButtonKind.Quiet -> c.accent
    }
    Row(
        modifier = modifier
            .graphicsLayer {
                // Glass gives like jelly: squashed one way, it spreads the other.
                scaleX = if (chunky) 1f else if (glassy) 1f + (1f - scale) * 0.45f else scale
                scaleY = if (chunky) 1f else scale
                translationY = if (chunky) pressDepth * 3.dp.toPx() else 0f
                fade(if (enabled) 1f else 0.45f, glassy)
            }
            .heightIn(min = 52.dp)
            .drawBehind {
                if (chunky) {
                    val depth = (1f - pressDepth) * 4.dp.toPx()
                    drawRoundRect(edgeColour, topLeft = Offset(0f, depth), size = size, cornerRadius = CornerRadius(size.height / 2))
                }
            }
            .plate(shape, bg, if (kind == ButtonKind.Primary) Pane.ACCENT else Pane.RAISED, press = { ((1f - scale) / 0.08f) })
            .drawBehind {
                if (glossy) {
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.38f),
                            0.5f to Color.White.copy(alpha = 0.08f),
                            0.51f to Color.Transparent,
                        ),
                    )
                }
            }
            .then(
                if (kind == ButtonKind.Secondary && !glassy) Modifier.border(Ex.shapes.cardBorder, c.outline, shape) else Modifier,
            )
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = fg),
                enabled = enabled,
                role = Role.Button,
            ) {
                haptic(view)
                onClick()
            }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = Ex.type.label, color = fg)
    }
}
