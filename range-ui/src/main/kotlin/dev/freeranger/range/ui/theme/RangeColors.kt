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
 *
 * `primary` is the accent as text, icons and lines on those greys; `primaryFixed` is it as a fill
 * with `onPrimaryFixed` text on it, a shade deeper where white wouldn't be readable on the first.
 */
@Immutable
data class RangeAccent(val light: ColorScheme, val dark: ColorScheme)

object RangeAccents {
    /** A clear sky blue, the colour of a selection in a design tool. White text needs it a shade deeper. */
    val Tasks = RangeAccent(
        light = rangeLight(
            primary = Color(0xFF0870C6),
            container = Color(0xFFE5F4FF),
            onContainer = Color(0xFF0B4A7A),
        ),
        dark = rangeDark(
            primary = Color(0xFF0D99FF),
            onPrimary = Color.White,
            fill = Color(0xFF0A78D4),
            container = Color(0xFF123A57),
            onContainer = Color(0xFFD6EDFF),
            selection = Color(0xFF123A57),
        ),
    )

    /** A clear green, the colour a design tool gives success. Bright on dark, a shade deeper on light for white text. */
    val Lift = RangeAccent(
        light = rangeLight(
            primary = Color(0xFF0D9A4E),
            container = Color(0xFFE2F7EA),
            onContainer = Color(0xFF0A5A2E),
        ),
        dark = rangeDark(
            primary = Color(0xFF14AE5C),
            onPrimary = Color.White,
            container = Color(0xFF0E3B24),
            onContainer = Color(0xFFCFF5DD),
            selection = Color(0xFF0E3B24),
        ),
    )

    /** A clear rose red, like the app's icon. */
    val Calc = RangeAccent(
        light = rangeLight(
            primary = Color(0xFFE0284A),
            container = Color(0xFFFFE6EA),
            onContainer = Color(0xFF7D1022),
        ),
        dark = rangeDark(
            primary = Color(0xFFF2455C),
            onPrimary = Color.White,
            container = Color(0xFF4A1820),
            onContainer = Color(0xFFFFD9DE),
            selection = Color(0xFF4A1820),
        ),
    )

    /**
     * A clear yellow, like a sticky note, with dark text on it. Yellow text can't be read on a
     * light page, so light mode uses a deep amber with white text instead.
     */
    val Notes = RangeAccent(
        light = rangeLight(
            primary = Color(0xFFB87700),
            container = Color(0xFFFFF3CC),
            onContainer = Color(0xFF5C3D00),
        ),
        dark = rangeDark(
            primary = Color(0xFFFFC700),
            onPrimary = Color(0xFF1E1E1E),
            container = Color(0xFF4D3D00),
            onContainer = Color(0xFFFFF0B3),
            selection = Color(0xFF4D3D00),
        ),
    )
}

private fun rangeLight(primary: Color, container: Color, onContainer: Color) = lightColorScheme(
    primary = primary,
    onPrimary = Color.White,
    primaryContainer = container,
    onPrimaryContainer = onContainer,
    primaryFixed = primary,
    onPrimaryFixed = Color.White,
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

private fun rangeDark(
    primary: Color,
    onPrimary: Color,
    container: Color,
    onContainer: Color,
    selection: Color,
    fill: Color = primary,
) = darkColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = container,
    onPrimaryContainer = onContainer,
    primaryFixed = fill,
    onPrimaryFixed = onPrimary,
    // The snackbar: a raised grey with its action in the accent's pale tint, not a white slab.
    inversePrimary = onContainer,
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
    inverseSurface = Color(0xFF404040),
    inverseOnSurface = Color.White,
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
