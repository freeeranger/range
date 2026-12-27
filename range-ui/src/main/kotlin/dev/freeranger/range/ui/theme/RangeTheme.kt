package dev.freeranger.range.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.freeranger.range.ui.R
import dev.freeranger.range.ui.settings.RangeAppearance
import dev.freeranger.range.ui.settings.ThemeMode

private fun inter(weight: Int) = Font(
    resId = R.font.inter,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** Inter ships as one variable font (100–900), so every weight comes from the same file. */
val Inter = FontFamily(
    inter(400),
    inter(500),
    inter(600),
    inter(700),
)

/**
 * Material's type scale in Inter, tightened the way Inter likes it: headings semibold with
 * negative tracking, body text a touch tighter, labels medium.
 */
private val RangeTypography = Typography().run {
    fun TextStyle.range(weight: FontWeight, tracking: Double) =
        copy(fontFamily = Inter, fontWeight = weight, letterSpacing = (fontSize.value * tracking).sp)
    copy(
        displayLarge = displayLarge.range(FontWeight.Normal, -0.03),
        displayMedium = displayMedium.range(FontWeight.Normal, -0.03),
        displaySmall = displaySmall.range(FontWeight.Normal, -0.025),
        headlineLarge = headlineLarge.range(FontWeight.SemiBold, -0.025),
        headlineMedium = headlineMedium.range(FontWeight.SemiBold, -0.025),
        headlineSmall = headlineSmall.range(FontWeight.SemiBold, -0.02),
        titleLarge = titleLarge.range(FontWeight.SemiBold, -0.017),
        titleMedium = titleMedium.range(FontWeight.SemiBold, -0.011),
        titleSmall = titleSmall.range(FontWeight.SemiBold, -0.006),
        bodyLarge = bodyLarge.range(FontWeight.Normal, -0.011),
        bodyMedium = bodyMedium.range(FontWeight.Normal, -0.006),
        bodySmall = bodySmall.range(FontWeight.Normal, 0.0),
        labelLarge = labelLarge.range(FontWeight.Medium, -0.006),
        labelMedium = labelMedium.range(FontWeight.Medium, 0.0),
        labelSmall = labelSmall.range(FontWeight.Medium, 0.0),
    )
}

/** Small, even corners: cards and fields read as panels rather than bubbles. Sheets stay softer. */
private val RangeShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(22.dp),
)

/** Whether these settings put the app in dark mode right now. */
@Composable
fun RangeAppearance.isDark(): Boolean = when (theme) {
    ThemeMode.System -> isSystemInDarkTheme()
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}

/**
 * Material 3 in Inter on neutral greys, with the app's [accent] for what is selected or primary;
 * Material You colours from the wallpaper instead if turned on. Light or dark follows [appearance].
 * Screens use `MaterialTheme` directly, and range-ui's components where Material's are too round or tall.
 */
@Composable
fun RangeTheme(accent: RangeAccent, appearance: RangeAppearance = RangeAppearance(), content: @Composable () -> Unit) {
    val dark = appearance.isDark()
    val context = LocalContext.current
    val colors = remember(accent, appearance, dark, context) {
        val base = when {
            // Material You's own accent is made to be read on and as text alike.
            appearance.dynamicColor -> (if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context))
                .let { it.copy(primaryFixed = it.primary, onPrimaryFixed = it.onPrimary) }
            dark -> accent.dark
            else -> accent.light
        }
        if (dark && appearance.pureBlack) base.pureBlack() else base
    }
    MaterialTheme(colorScheme = colors, typography = RangeTypography, shapes = RangeShapes, content = content)
}
