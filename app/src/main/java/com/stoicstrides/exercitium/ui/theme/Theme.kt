package com.stoicstrides.exercitium.ui.theme

import com.stoicstrides.exercitium.ui.scene.LocalAlive
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.stoicstrides.exercitium.data.settings.CandyPattern
import com.stoicstrides.exercitium.data.settings.ThemeFamily

@Immutable
data class ExShapes(
    val card: Shape,
    val button: Shape,
    val pill: Shape,
    val cardBorder: Dp,
)

private fun shapesFor(family: ThemeFamily) = when (family) {
    ThemeFamily.DARK_ACADEMIA -> ExShapes(
        card = RoundedCornerShape(20.dp),
        button = RoundedCornerShape(16.dp),
        pill = RoundedCornerShape(50),
        cardBorder = 1.dp,
    )
    ThemeFamily.CANDY_PINK -> ExShapes(
        card = RoundedCornerShape(24.dp),
        button = RoundedCornerShape(50),
        pill = RoundedCornerShape(50),
        cardBorder = 2.5.dp,
    )
    ThemeFamily.ABYSS -> ExShapes(
        card = RoundedCornerShape(22.dp),
        button = RoundedCornerShape(50),
        pill = RoundedCornerShape(50),
        cardBorder = 0.75.dp,
    )
    ThemeFamily.RIBBON -> ExShapes(
        card = RoundedCornerShape(26.dp),
        button = RoundedCornerShape(50),
        pill = RoundedCornerShape(50),
        cardBorder = 1.dp,
    )
}

private val LocalExColors = staticCompositionLocalOf { Palettes.of(ThemeFamily.DARK_ACADEMIA, true) }
private val LocalExType = staticCompositionLocalOf { typeFor(ThemeFamily.DARK_ACADEMIA) }
private val LocalExShapes = staticCompositionLocalOf { shapesFor(ThemeFamily.DARK_ACADEMIA) }
private val LocalThemeFamily = staticCompositionLocalOf { ThemeFamily.DARK_ACADEMIA }
val LocalPattern = staticCompositionLocalOf { CandyPattern.POLKA_DOTS }

/** Shorthand: `Ex.colors.accent`, `Ex.type.title`, `Ex.shapes.card`. */
object Ex {
    val colors: ExColors
        @Composable get() = LocalExColors.current
    val type: ExType
        @Composable get() = LocalExType.current
    val shapes: ExShapes
        @Composable get() = LocalExShapes.current
    val family: ThemeFamily
        @Composable get() = LocalThemeFamily.current
    val reducedMotion: Boolean
        @Composable get() = LocalReducedMotion.current
    val feel: Feel
        @Composable get() = LocalFeel.current
}

@Composable
fun ExercitiumTheme(
    family: ThemeFamily,
    colors: ExColors,
    reducedMotion: Boolean,
    pattern: CandyPattern = CandyPattern.POLKA_DOTS,
    glass: Boolean = false,
    /** Whether living things in a theme may move by themselves. */
    alive: Boolean = true,
    content: @Composable () -> Unit,
) {
    val type = remember(family) { typeFor(family) }
    val shapes = remember(family) { shapesFor(family) }
    val scheme = remember(colors) {
        val base = if (colors.isDark) darkColorScheme() else lightColorScheme()
        base.copy(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            primaryContainer = colors.accentSoft,
            onPrimaryContainer = colors.text,
            secondary = colors.selection,
            onSecondary = colors.onSelection,
            background = colors.background,
            onBackground = colors.text,
            surface = colors.surface,
            onSurface = colors.text,
            onSurfaceVariant = colors.textMuted,
            surfaceVariant = colors.surfaceRaised,
            surfaceContainerLowest = colors.surface,
            surfaceContainerLow = colors.surface,
            surfaceContainer = colors.surfaceRaised,
            surfaceContainerHigh = colors.surfaceRaised,
            surfaceContainerHighest = colors.surfaceRaised,
            inverseSurface = colors.text,
            inverseOnSurface = colors.background,
            inversePrimary = colors.accentSoft,
            outline = colors.outline,
            outlineVariant = colors.outline,
            error = colors.danger,
        )
    }
    CompositionLocalProvider(
        LocalExColors provides colors,
        LocalExType provides type,
        LocalExShapes provides shapes,
        LocalThemeFamily provides family,
        LocalReducedMotion provides reducedMotion,
        LocalFeel provides remember(family, glass) { Feel(candy = family.soft, glass = glass) },
        LocalPattern provides pattern,
        LocalAlive provides (alive && !reducedMotion),
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = remember(type) { materialTypography(type.family) },
            content = content,
        )
    }
}
