package com.stoicstrides.exercitium.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.stoicstrides.exercitium.R
import com.stoicstrides.exercitium.data.settings.ThemeFamily

// Fonts are packaged in the app (SIL Open Font Licence). Nothing is downloaded.
// Both files are variable fonts; each weight below sets the font's weight axis.
val Garamond = FontFamily(
    Font(R.font.eb_garamond, FontWeight.Normal),
    Font(R.font.eb_garamond, FontWeight.Medium),
    Font(R.font.eb_garamond, FontWeight.SemiBold),
    Font(R.font.eb_garamond, FontWeight.Bold),
    Font(R.font.eb_garamond_italic, FontWeight.Normal, FontStyle.Italic),
)

val Fredoka = FontFamily(
    Font(R.font.fredoka, FontWeight.Normal),
    Font(R.font.fredoka, FontWeight.Medium),
    Font(R.font.fredoka, FontWeight.SemiBold),
    Font(R.font.fredoka, FontWeight.Bold),
)

@Immutable
data class ExType(
    val display: TextStyle,
    val title: TextStyle,
    val body: TextStyle,
    val bodySmall: TextStyle,
    val label: TextStyle,
    val number: TextStyle,
    val family: FontFamily,
)

/** Lining, tabular figures so rolling numbers line up. */
private const val NUMBER_FEATURES = "lnum, tnum"

fun typeFor(family: ThemeFamily): ExType = when (family) {
    ThemeFamily.DARK_ACADEMIA -> ExType(
        display = TextStyle(fontFamily = Garamond, fontWeight = FontWeight.SemiBold, fontSize = 36.sp, lineHeight = 40.sp),
        title = TextStyle(fontFamily = Garamond, fontWeight = FontWeight.SemiBold, fontSize = 23.sp, lineHeight = 28.sp),
        body = TextStyle(fontFamily = Garamond, fontWeight = FontWeight.Normal, fontSize = 18.sp, lineHeight = 24.sp),
        bodySmall = TextStyle(fontFamily = Garamond, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 20.sp),
        label = TextStyle(fontFamily = Garamond, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, letterSpacing = 0.03.em),
        number = TextStyle(fontFamily = Garamond, fontWeight = FontWeight.Medium, fontSize = 40.sp, fontFeatureSettings = NUMBER_FEATURES),
        family = Garamond,
    )
    ThemeFamily.CANDY_PINK -> ExType(
        display = TextStyle(fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 32.sp, lineHeight = 38.sp),
        title = TextStyle(fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 26.sp),
        body = TextStyle(fontFamily = Fredoka, fontWeight = FontWeight.Normal, fontSize = 17.sp, lineHeight = 23.sp),
        bodySmall = TextStyle(fontFamily = Fredoka, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 19.sp),
        label = TextStyle(fontFamily = Fredoka, fontWeight = FontWeight.Medium, fontSize = 15.sp, letterSpacing = 0.02.em),
        number = TextStyle(fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 38.sp, fontFeatureSettings = NUMBER_FEATURES),
        family = Fredoka,
    )
}

/** Material components (dialogs, text fields, snackbars) use the same font. */
fun materialTypography(family: FontFamily): Typography {
    val t = Typography()
    fun TextStyle.f() = copy(fontFamily = family)
    return Typography(
        displayLarge = t.displayLarge.f(), displayMedium = t.displayMedium.f(), displaySmall = t.displaySmall.f(),
        headlineLarge = t.headlineLarge.f(), headlineMedium = t.headlineMedium.f(), headlineSmall = t.headlineSmall.f(),
        titleLarge = t.titleLarge.f(), titleMedium = t.titleMedium.f(), titleSmall = t.titleSmall.f(),
        bodyLarge = t.bodyLarge.f(), bodyMedium = t.bodyMedium.f(), bodySmall = t.bodySmall.f(),
        labelLarge = t.labelLarge.f(), labelMedium = t.labelMedium.f(), labelSmall = t.labelSmall.f(),
    )
}
