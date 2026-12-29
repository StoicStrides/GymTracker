package com.stoicstrides.exercitium.ui.components

import com.stoicstrides.exercitium.ui.scene.SceneOrnament
import com.stoicstrides.exercitium.ui.glass.plate
import com.stoicstrides.exercitium.ui.glass.Pane
import com.stoicstrides.exercitium.ui.glass.LocalGlass
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.stoicstrides.exercitium.data.settings.ThemeFamily
import com.stoicstrides.exercitium.ui.theme.Ex

/**
 * A panel. Dark academia: a soft card with a fine inner rule, like a bookplate.
 * Abyss and Ribbon: a plain one, with only a fine edge.
 * Candy pink: a cream panel with a thick pink edge, a chunky drop edge, and its title in a pill tab.
 */
@Composable
fun ExCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Ex.colors
    val shape = Ex.shapes.card
    val glassy = LocalGlass.current != null
    val bookplate = Ex.family == ThemeFamily.DARK_ACADEMIA
    if (Ex.family == ThemeFamily.CANDY_PINK) {
        Box(modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .padding(top = if (title != null) 16.dp else 0.dp, bottom = 4.dp)
                    .fillMaxWidth()
                    .drawBehind {
                        if (!glassy) drawRoundRect(
                            c.outline,
                            topLeft = Offset(0f, 4.dp.toPx()),
                            size = size,
                            cornerRadius = CornerRadius(24.dp.toPx()),
                        )
                    }
                    .plate(shape, c.surface, Pane.CARD, c.outline, Ex.shapes.cardBorder)
                    .padding(start = 18.dp, end = 18.dp, bottom = 18.dp, top = if (title != null) 26.dp else 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
            if (title != null) {
                Box(
                    Modifier
                        .padding(start = 16.dp)
                        .plate(Ex.shapes.pill, c.accent, Pane.ACCENT, c.outline, Ex.shapes.cardBorder)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Text(title, style = Ex.type.label, color = c.onAccent)
                }
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .plate(shape, c.surface, Pane.CARD, c.outline, Ex.shapes.cardBorder)
                .drawWithContent {
                    drawContent()
                    if (glassy || !bookplate) return@drawWithContent
                    val inset = 5.dp.toPx()
                    drawRoundRect(
                        c.outline.copy(alpha = 0.55f),
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - 2 * inset, size.height - 2 * inset),
                        cornerRadius = CornerRadius(15.dp.toPx()),
                        style = Stroke(0.75.dp.toPx()),
                    )
                }
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (title != null) {
                Text(title, style = Ex.type.title, color = c.text)
            }
            content()
        }
    }
}

@Composable
fun ScreenHeader(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    val c = Ex.colors
    val candy = Ex.family == ThemeFamily.CANDY_PINK
    Column(modifier.padding(top = 12.dp, bottom = 4.dp)) {
        Text(
            title,
            style = if (candy && LocalGlass.current == null) {
                Ex.type.display.copy(shadow = Shadow(color = c.outline, offset = Offset(0f, 5f), blurRadius = 0f))
            } else {
                Ex.type.display
            },
            color = c.text,
        )
        if (Ex.family == ThemeFamily.DARK_ACADEMIA) Ornament() else if (!candy) SceneOrnament()
        if (subtitle != null) {
            Text(subtitle, style = Ex.type.body, color = c.textMuted)
        }
    }
}

/** A fine rule with a small four-point star: a quiet flourish under Dark academia headings. */
@Composable
private fun Ornament() {
    val c = Ex.colors
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(28.dp).height(1.dp).background(c.accent.copy(alpha = 0.6f)))
        Spacer(Modifier.width(6.dp))
        Canvas(Modifier.size(10.dp)) {
            val w = size.width
            val h = size.height
            val p = Path().apply {
                moveTo(w / 2, 0f)
                quadraticTo(w * 0.56f, h * 0.44f, w, h / 2)
                quadraticTo(w * 0.56f, h * 0.56f, w / 2, h)
                quadraticTo(w * 0.44f, h * 0.56f, 0f, h / 2)
                quadraticTo(w * 0.44f, h * 0.44f, w / 2, 0f)
                close()
            }
            drawPath(p, c.accent)
        }
        Spacer(Modifier.width(6.dp))
        Box(Modifier.width(28.dp).height(1.dp).background(c.accent.copy(alpha = 0.6f)))
    }
}

@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, style = Ex.type.label, color = Ex.colors.textMuted, modifier = modifier)
}

@Composable
fun MutedText(text: String, modifier: Modifier = Modifier) {
    Text(text, style = Ex.type.bodySmall, color = Ex.colors.textMuted, modifier = modifier)
}
