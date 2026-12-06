package org.echno.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// How the Material roles map onto the brand: primary = navy (the main action, the selected chip,
// links), primaryContainer = the pale blue behind icons and quieter actions, secondary = amber
// (progress, the section in view), tertiary = green (done), surface = the cool ground,
// surfaceContainerLowest = the white cards on it, surfaceVariant = the grey track (search fields,
// unselected chips, the empty part of a bar).

private val LightColorScheme =
    lightColorScheme(
        primary = ActionNavy,
        onPrimary = Color.White,
        primaryContainer = NavyTint,
        onPrimaryContainer = ActionNavy,
        secondary = DuskAmber,
        onSecondary = SiteInk,
        secondaryContainer = AmberTint,
        onSecondaryContainer = AmberText,
        tertiary = SiteGreen,
        onTertiary = Color.White,
        tertiaryContainer = GreenTint,
        onTertiaryContainer = SiteGreen,
        background = SiteGround,
        onBackground = SiteInk,
        surface = SiteGround,
        onSurface = SiteInk,
        surfaceVariant = CardTrack,
        onSurfaceVariant = InkMuted,
        surfaceContainerLowest = CardWhite,
        surfaceContainerLow = CardWhite,
        surfaceContainer = CardWhite,
        surfaceContainerHigh = CardWhite,
        surfaceContainerHighest = CardTrack,
        outline = FieldOutline,
        outlineVariant = CardRule,
        error = SiteRed,
        onError = Color.White,
        errorContainer = RedTint,
        onErrorContainer = SiteRed
    )

private val DarkColorScheme =
    darkColorScheme(
        primary = NightAction,
        onPrimary = NightGround,
        primaryContainer = NightNavyTint,
        onPrimaryContainer = NightOnNavyTint,
        secondary = NightAmber,
        onSecondary = SiteInk,
        secondaryContainer = NightAmberTint,
        onSecondaryContainer = NightAmber,
        tertiary = NightGreen,
        onTertiary = NightGround,
        tertiaryContainer = NightGreenTint,
        onTertiaryContainer = NightGreen,
        background = NightGround,
        onBackground = NightInk,
        surface = NightGround,
        onSurface = NightInk,
        surfaceVariant = NightTrack,
        onSurfaceVariant = NightInkMuted,
        surfaceContainerLowest = NightCard,
        surfaceContainerLow = NightCard,
        surfaceContainer = NightCard,
        surfaceContainerHigh = NightTrack,
        surfaceContainerHighest = NightTrack,
        outline = NightOutline,
        outlineVariant = NightRule,
        error = NightRed,
        onError = NightGround,
        errorContainer = NightRedTint,
        onErrorContainer = NightRed
    )

/**
 * Colours Material has no role for: the logo, amber used as text, the hairline between rows in a
 * card, the initials disc, and the status colours, each a strong colour (a dot, an icon) with a
 * pale tint to sit on. [violet] is the one colour that isn't a status: some Menu icon tiles.
 */
@Immutable
data class EchnoColors(
    val brand: Color,
    val amberText: Color,
    val cardRule: Color,
    val avatar: Color,
    val onAvatar: Color,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val violet: Color,
    val violetContainer: Color
)

private val LightEchnoColors =
    EchnoColors(
        brand = EchnoNavy,
        amberText = AmberText,
        cardRule = CardTrack,
        avatar = NavyTint,
        onAvatar = ActionNavy,
        success = SiteGreen,
        successContainer = GreenTint,
        warning = DuskAmber,
        warningContainer = AmberTint,
        danger = SiteRed,
        dangerContainer = RedTint,
        info = SiteBlue,
        infoContainer = BlueTint,
        violet = SiteViolet,
        violetContainer = VioletTint
    )

private val DarkEchnoColors =
    EchnoColors(
        brand = NightInk,
        amberText = NightAmber,
        cardRule = NightRule,
        avatar = NightNavyTint,
        onAvatar = NightOnNavyTint,
        success = NightGreen,
        successContainer = NightGreenTint,
        warning = NightAmber,
        warningContainer = NightAmberTint,
        danger = NightRed,
        dangerContainer = NightRedTint,
        info = NightBlue,
        infoContainer = NightBlueTint,
        violet = NightViolet,
        violetContainer = NightVioletTint
    )

private val LocalEchnoColors = staticCompositionLocalOf { LightEchnoColors }

/** Read the brand colours as `EchnoTheme.colors.success`, next to `MaterialTheme.colorScheme`. */
object EchnoTheme {
    val colors: EchnoColors
        @Composable
        @ReadOnlyComposable
        get() = LocalEchnoColors.current
}

/**
 * The app theme. Android 12+'s wallpaper-based dynamic colour is deliberately not used: the
 * brand colours carry meaning (navy = the main action, amber = progress), which a wallpaper
 * palette would lose.
 */
@Composable
fun EchnoTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalEchnoColors provides if (darkTheme) DarkEchnoColors else LightEchnoColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
            typography = Typography,
            shapes = Shapes,
            content = content
        )
    }
}
