package dev.freeranger.range.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * An app's own colours, used unless Material You is turned on: one accent on neutral greys, in a
 * light and a dark variant. The greys are untinted, as in design tools: the page, raised cards on
 * it and fields in those cards, with the accent kept for what is selected or primary.
 */
@Immutable
data class RangeAccent(val light: ColorScheme, val dark: ColorScheme)

object RangeAccents {
    /** A clear sky blue, the colour of a selection in a design tool. */
    val Tasks = RangeAccent(
        light = rangeLight(
            primary = Color(0xFF0C8CE9),
            container = Color(0xFFE5F4FF),
            onContainer = Color(0xFF0B4A7A),
        ),
        dark = rangeDark(
            primary = Color(0xFF0D99FF),
            onPrimary = Color.White,
            container = Color(0xFF123A57),
            onContainer = Color(0xFFD6EDFF),
            selection = Color(0xFF123A57),
        ),
    )

    /** Tailwind teal. 700 rather than 600 in light mode, so white text on it stays readable. */
    val Lift = RangeAccent(
        light = rangeLight(
            primary = Color(0xFF0F766E),
            container = Color(0xFFCCFBF1),
            onContainer = Color(0xFF134E4A),
        ),
        dark = rangeDark(
            primary = Color(0xFF5EEAD4),
            onPrimary = Color(0xFF042F2E),
            container = Color(0xFF115E59),
            onContainer = Color(0xFFCCFBF1),
            selection = Color(0xFF134E4A),
        ),
    )

    /** Tailwind rose. 700 in light mode, so white text on it stays readable. */
    val Calc = RangeAccent(
        light = rangeLight(
            primary = Color(0xFFBE123C),
            container = Color(0xFFFFE4E6),
            onContainer = Color(0xFF881337),
        ),
        dark = rangeDark(
            primary = Color(0xFFFDA4AF),
            onPrimary = Color(0xFF4C0519),
            container = Color(0xFF9F1239),
            onContainer = Color(0xFFFFE4E6),
            selection = Color(0xFF881337),
        ),
    )

    /** Tailwind amber. 700 in light mode, so white text on it stays readable. */
    val Notes = RangeAccent(
        light = rangeLight(
            primary = Color(0xFFB45309),
            container = Color(0xFFFEF3C7),
            onContainer = Color(0xFF78350F),
        ),
        dark = rangeDark(
            primary = Color(0xFFFCD34D),
            onPrimary = Color(0xFF451A03),
            container = Color(0xFF92400E),
            onContainer = Color(0xFFFEF3C7),
            selection = Color(0xFF78350F),
        ),
    )
}

private fun rangeLight(primary: Color, container: Color, onContainer: Color) = lightColorScheme(
    primary = primary,
    onPrimary = Color.White,
    primaryContainer = container,
    onPrimaryContainer = onContainer,
    inversePrimary = container,
    secondary = primary,
    onSecondary = Color.White,
    // Selected segments, chips and tabs: raised in grey, not tinted.
    secondaryContainer = Color(0xFFFFFFFF),
    onSecondaryContainer = Color(0xFF1E1E1E),
    tertiary = primary,
    onTertiary = Color.White,
    tertiaryContainer = container,
    onTertiaryContainer = onContainer,
    background = Color(0xFFF5F5F5),
    onBackground = Color(0xFF1E1E1E),
    surface = Color(0xFFF5F5F5),
    onSurface = Color(0xFF1E1E1E),
    surfaceVariant = Color(0xFFEBEBEB),
    onSurfaceVariant = Color(0xFF6E6E6E),
    surfaceTint = Color.Transparent,
    inverseSurface = Color(0xFF2C2C2C),
    inverseOnSurface = Color(0xFFF5F5F5),
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFE6E6E6),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAFAFA),
    // Cards.
    surfaceContainer = Color.White,
    // Fields and pressed rows inside cards.
    surfaceContainerHigh = Color(0xFFEFEFEF),
    surfaceContainerHighest = Color(0xFFE6E6E6),
    outline = Color(0xFFB3B3B3),
    outlineVariant = Color(0xFFE6E6E6),
    error = Color(0xFFE5391D),
    onError = Color.White,
    errorContainer = Color(0xFFFFE2DB),
    onErrorContainer = Color(0xFF7A1A08),
)

private fun rangeDark(primary: Color, onPrimary: Color, container: Color, onContainer: Color, selection: Color) = darkColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = container,
    onPrimaryContainer = onContainer,
    inversePrimary = container,
    secondary = primary,
    onSecondary = onPrimary,
    // Selected segments, chips and tabs: raised in grey, not tinted.
    secondaryContainer = Color(0xFF444444),
    onSecondaryContainer = Color.White,
    tertiary = primary,
    onTertiary = onPrimary,
    tertiaryContainer = selection,
    onTertiaryContainer = onContainer,
    background = Color(0xFF1E1E1E),
    onBackground = Color.White,
    surface = Color(0xFF1E1E1E),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF383838),
    onSurfaceVariant = Color(0xFFA3A3A3),
    surfaceTint = Color.Transparent,
    inverseSurface = Color(0xFFF5F5F5),
    inverseOnSurface = Color(0xFF1E1E1E),
    surfaceBright = Color(0xFF383838),
    surfaceDim = Color(0xFF1E1E1E),
    surfaceContainerLowest = Color(0xFF181818),
    surfaceContainerLow = Color(0xFF252525),
    // Cards.
    surfaceContainer = Color(0xFF2C2C2C),
    // Fields and pressed rows inside cards.
    surfaceContainerHigh = Color(0xFF383838),
    surfaceContainerHighest = Color(0xFF404040),
    outline = Color(0xFF6B6B6B),
    outlineVariant = Color(0xFF3D3D3D),
    error = Color(0xFFFF6B4A),
    onError = Color(0xFF3A0B00),
    errorContainer = Color(0xFF5C1A0A),
    onErrorContainer = Color(0xFFFFDAD1),
)

/** Dark mode on a true black page, for OLED screens. Cards and fields step down so they don't glare. */
internal fun ColorScheme.pureBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF141414),
    surfaceContainer = Color(0xFF1A1A1A),
    surfaceContainerHigh = Color(0xFF262626),
    surfaceContainerHighest = Color(0xFF303030),
    outlineVariant = Color(0xFF2A2A2A),
)
