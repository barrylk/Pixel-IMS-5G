package dev.bluehouse.enablevolte.ui.theme

import android.app.Activity
import dev.bluehouse.enablevolte.Festival
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/**
 * Tokens Material's own scheme has no slot for.
 *
 * Panel fill, hairline and the signal ramp are not "primary" or "surface" in
 * Material's sense — they mean something specific here, and routing them
 * through an approximate Material slot is how a palette quietly loses its
 * meaning.
 */
data class InstrumentColors(
    val frost: Color,
    val frostHigh: Color,
    val edge: Color,
    val edgeBright: Color,
    val good: Color,
    val fair: Color,
    val poor: Color,
    val ember: Color,
    val pulse: Color,
    val glow: Color,
    val sheen: Color,
    /** The highlight where light enters a pane, at its top-leading corner. */
    val specular: Color,
    /** The coloured edge light at a pane's lower-trailing rim. */
    val caustic: Color,
    /** The faint shade where light leaves a pane. */
    val shade: Color,
    /** Fill for bars that content scrolls beneath, where more opacity keeps text legible. */
    val scrim: Color,
    val pools: List<Color>,
    /** Solid fill for content cards: readings, checks and settings. */
    val card: Color,
    /** Divider between rows inside a card. */
    val hairline: Color,
    val isDark: Boolean,
)

private val DarkInstrument =
    InstrumentColors(
        frost = FrostDark,
        frostHigh = FrostDarkHigh,
        edge = EdgeDark,
        edgeBright = EdgeDarkBright,
        good = Good,
        fair = Fair,
        poor = Poor,
        ember = Ember,
        pulse = Pulse,
        glow = Signal,
        sheen = SheenDark,
        specular = SpecularDark,
        caustic = CausticDark,
        shade = ShadeDark,
        scrim = ScrimDark,
        pools = listOf(PoolCyanDark, PoolVioletDark, PoolEmberDark),
        card = Hull,
        hairline = Color(0x99545458),
        isDark = true,
    )

val LocalInstrument = staticCompositionLocalOf { DarkInstrument }

private val LightInstrument =
    InstrumentColors(
        frost = FrostLight,
        frostHigh = FrostLightHigh,
        edge = EdgeLight,
        edgeBright = EdgeLightBright,
        good = GoodDeep,
        fair = FairDeep,
        poor = PoorDeep,
        ember = EmberDeep,
        pulse = Pulse,
        glow = SignalDeep,
        sheen = SheenLight,
        specular = SpecularLight,
        caustic = CausticLight,
        shade = ShadeLight,
        scrim = ScrimLight,
        pools = listOf(PoolCyanLight, PoolVioletLight, PoolEmberLight),
        card = PaperHull,
        hairline = Color(0x4A3C3C43),
        isDark = false,
    )

private val DarkColorScheme =
    darkColorScheme(
        primary = Signal,
        onPrimary = Color(0xFF00212C),
        secondary = Ember,
        onSecondary = Color(0xFF2A1600),
        tertiary = Signal,
        background = Deck,
        onBackground = Ink,
        surface = Hull,
        onSurface = Ink,
        surfaceContainerLowest = Void,
        surfaceContainerLow = Deck,
        surfaceContainer = Hull,
        surfaceContainerHigh = HullHigh,
        surfaceContainerHighest = HullHigh,
        surfaceVariant = HullHigh,
        onSurfaceVariant = InkDim,
        secondaryContainer = Color(0x333CE0FF),
        onSecondaryContainer = Ink,
        outline = EdgeDark,
        outlineVariant = EdgeDark,
        error = Poor,
        onError = Color(0xFF2B0007),
    )

private val LightColorScheme =
    lightColorScheme(
        primary = SignalDeep,
        onPrimary = Color(0xFFFFFFFF),
        secondary = EmberDeep,
        onSecondary = Color(0xFFFFFFFF),
        tertiary = SignalDeep,
        background = Paper,
        onBackground = PaperInk,
        surface = PaperHull,
        onSurface = PaperInk,
        surfaceContainerLowest = PaperHull,
        surfaceContainerLow = PaperHull,
        surfaceContainer = PaperHull,
        surfaceContainerHigh = PaperHullHigh,
        surfaceContainerHighest = PaperHullHigh,
        surfaceVariant = PaperHullHigh,
        onSurfaceVariant = PaperInkDim,
        secondaryContainer = Color(0x290068A8),
        onSecondaryContainer = PaperInk,
        outline = EdgeLight,
        outlineVariant = EdgeLight,
        error = PoorDeep,
        onError = Color(0xFFFFFFFF),
    )

/**
 * Radii are soft again.
 *
 * 1.0.9 cut them to 10dp to look severe, which made panels read as boxes ruled
 * onto the page. Glass has thickness, and thickness has a radius.
 */
/**
 * The season only colours the light behind the page. Text, cards and the signal colours keep their
 * meaning and contrast.
 */
private fun InstrumentColors.dressedFor(festival: Festival?): InstrumentColors = when (festival) {
    null -> this
    Festival.CHRISTMAS -> copy(
        pools = if (isDark) {
            listOf(Color(0xFF7D1426), Color(0xFF0E5A35), Color(0xFF5A1420))
        } else {
            listOf(Color(0xFFFFC9CF), Color(0xFFC4EBD2), Color(0xFFFFDCDF))
        },
    )
    Festival.NEW_YEAR -> copy(
        pools = if (isDark) {
            listOf(Color(0xFF6B4A0A), Color(0xFF3C2378), Color(0xFF5E4310))
        } else {
            listOf(Color(0xFFFFE6A8), Color(0xFFDDD0FF), Color(0xFFFFEDC4))
        },
    )
}

/** Whole-UI scale so the concept reads at its intended size on a ~411 dp Pixel. */
private const val UI_SCALE = 1.0f

private val InstrumentShapes =
    Shapes(
        extraSmall = RoundedCornerShape(12.dp),
        small = RoundedCornerShape(16.dp),
        medium = RoundedCornerShape(20.dp),
        large = RoundedCornerShape(26.dp),
        extraLarge = RoundedCornerShape(32.dp),
    )

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("ktlint:standard:function-naming")
@Composable
fun EnableVoLTETheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    festival: Festival? = null,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    // Dynamic colour stays off: the ramp means something, and a wallpaper does
    // not know what a good RSRP looks like.
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val instrument = (if (darkTheme) DarkInstrument else LightInstrument).dressedFor(festival)
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = Color.Transparent.toArgb()
            window.navigationBarColor = Color.Transparent.toArgb()
            window.isNavigationBarContrastEnforced = false
            // Re-run on every in-app theme change, not only on system changes.
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    // iOS point sizes map almost one-to-one onto a ~411 dp Pixel, so no extra scale is
    // applied (UI_SCALE = 1); the user's own font-size setting still applies.
    val base = LocalDensity.current
    val scaled = Density(base.density * UI_SCALE, base.fontScale)
    CompositionLocalProvider(LocalInstrument provides instrument, LocalDensity provides scaled) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = InstrumentShapes,
        ) {
            // iOS tap feel everywhere: a grey highlight instead of Android's ripple.
            CompositionLocalProvider(
                LocalIndication provides IosHighlight(if (darkTheme) Color(0xFF3A3A3C).copy(alpha = 0.55f) else Color(0xFFD1D1D6).copy(alpha = 0.55f)),
                LocalRippleConfiguration provides null,
                content = content,
            )
        }
    }
}
