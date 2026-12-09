package app.tus

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Style guide section 3: primitives. Screens never use these; they only fill the roles below.
private const val NEUTRAL_100 = 0xFFF5F6F7L
private const val NEUTRAL_150 = 0xFFEDEEF0L
private const val NEUTRAL_175 = 0xFFE2E3E6L
private const val NEUTRAL_200 = 0xFFE9EAECL
private const val NEUTRAL_250 = 0xFFD8D9DDL
private const val NEUTRAL_300 = 0xFFD1D3D7L
private const val NEUTRAL_500 = 0xFF888A96L
private const val NEUTRAL_600 = 0xFF656672L
private const val NEUTRAL_700 = 0xFF43444BL
private const val NEUTRAL_750 = 0xFF36363BL
private const val NEUTRAL_800 = 0xFF2C2C30L
private const val NEUTRAL_825 = 0xFF212124L
private const val NEUTRAL_900 = 0xFF1A1A1DL
private const val NEUTRAL_950 = 0xFF111213L

private const val BRAND_25 = 0xFFCFCFE7L
private const val BRAND_50 = 0xFFBBBBDDL
private const val BRAND_200 = 0xFF8E90C7L
private const val BRAND_500 = 0xFF4A61A6L
private const val BRAND_800 = 0xFF223D55L
private const val BRAND_900 = 0xFF193142L

private const val WARM_100 = 0xFFE6E3DAL
private const val WARM_200 = 0xFFCDCAC1L
private const val WARM_300 = 0xFFBEBBB2L

private const val ERROR_LIGHT = 0xFFC0262DL
private const val ERROR_CONTAINER_LIGHT = 0xFFFBE4E7L
private const val ON_ERROR_CONTAINER_LIGHT = 0xFF7A0F1FL
private const val ERROR_DARK = 0xFFFF3333L
private const val ERROR_CONTAINER_DARK = 0xFF330000L
private const val ON_ERROR_CONTAINER_DARK = 0xFFFF6666L
private const val PIN_LIGHT = 0xFFB3261EL
private const val PIN_DARK = 0xFFFF8A80L

/** Mark tile (#14171A): the brand ink used for modal scrims. */
private const val BRAND_INK = 0xFF14171AL

private val white = Color.White

/**
 * Section 4: the six roles Material 3 has no slot for, exposed next to [MaterialTheme.colorScheme].
 * Screens read these through [LocalTusColors].
 */
@Immutable
class TusColors(
    val route: Color,
    val pin: Color,
    val brand: Color,
    val onBrand: Color,
    val inkSoft: Color,
    val heading: Color,
)

private val lightExtras =
    TusColors(
        route = Color(BRAND_500),
        pin = Color(PIN_LIGHT),
        brand = Color(NEUTRAL_900),
        onBrand = Color(NEUTRAL_100),
        inkSoft = Color(NEUTRAL_700),
        heading = Color(NEUTRAL_950),
    )

private val darkExtras =
    TusColors(
        route = Color(BRAND_200),
        pin = Color(PIN_DARK),
        brand = Color(NEUTRAL_900),
        onBrand = Color(NEUTRAL_100),
        inkSoft = Color(WARM_300),
        heading = Color(WARM_100),
    )

val LocalTusColors = staticCompositionLocalOf { lightExtras }

private val lightScheme =
    lightColorScheme(
        primary = Color(BRAND_800),
        onPrimary = white,
        primaryContainer = Color(BRAND_25),
        onPrimaryContainer = Color(BRAND_900),
        inversePrimary = Color(BRAND_25),
        secondary = Color(NEUTRAL_700),
        onSecondary = white,
        secondaryContainer = Color(NEUTRAL_200),
        onSecondaryContainer = Color(NEUTRAL_800),
        background = Color(NEUTRAL_100),
        onBackground = Color(NEUTRAL_950),
        surface = white,
        onSurface = Color(NEUTRAL_950),
        surfaceVariant = Color(NEUTRAL_200),
        onSurfaceVariant = Color(NEUTRAL_700),
        inverseSurface = Color(NEUTRAL_950),
        inverseOnSurface = Color(NEUTRAL_100),
        surfaceContainerLowest = white,
        surfaceContainerLow = Color(NEUTRAL_100),
        surfaceContainer = Color(NEUTRAL_150),
        surfaceContainerHigh = Color(NEUTRAL_175),
        surfaceContainerHighest = Color(NEUTRAL_250),
        outline = Color(NEUTRAL_600),
        outlineVariant = Color(NEUTRAL_300),
        error = Color(ERROR_LIGHT),
        onError = white,
        errorContainer = Color(ERROR_CONTAINER_LIGHT),
        onErrorContainer = Color(ON_ERROR_CONTAINER_LIGHT),
        scrim = Color(BRAND_INK),
    )

private val darkScheme =
    darkColorScheme(
        primary = Color(BRAND_50),
        onPrimary = Color(NEUTRAL_950),
        primaryContainer = Color(BRAND_900),
        onPrimaryContainer = Color(BRAND_25),
        inversePrimary = Color(BRAND_900),
        secondary = Color(WARM_300),
        onSecondary = Color(NEUTRAL_950),
        secondaryContainer = Color(NEUTRAL_800),
        onSecondaryContainer = Color(WARM_200),
        background = Color(NEUTRAL_950),
        onBackground = Color(WARM_200),
        surface = Color(NEUTRAL_900),
        onSurface = Color(WARM_200),
        surfaceVariant = Color(NEUTRAL_800),
        onSurfaceVariant = Color(WARM_300),
        inverseSurface = Color(WARM_200),
        inverseOnSurface = Color(NEUTRAL_950),
        surfaceContainerLowest = Color(NEUTRAL_950),
        surfaceContainerLow = Color(NEUTRAL_900),
        surfaceContainer = Color(NEUTRAL_825),
        surfaceContainerHigh = Color(NEUTRAL_800),
        surfaceContainerHighest = Color(NEUTRAL_750),
        outline = Color(NEUTRAL_500),
        outlineVariant = Color(NEUTRAL_700),
        error = Color(ERROR_DARK),
        onError = Color(NEUTRAL_950),
        errorContainer = Color(ERROR_CONTAINER_DARK),
        onErrorContainer = Color(ON_ERROR_CONTAINER_DARK),
        scrim = Color(BRAND_INK),
    )

/** The one theme entry point. Dynamic colour is deliberately off so the brand palette is never overridden. */
@Composable
fun TusTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    CompositionLocalProvider(LocalTusColors provides if (dark) darkExtras else lightExtras) {
        MaterialTheme(
            colorScheme = if (dark) darkScheme else lightScheme,
            typography = tusTypography,
            shapes = Shapes(extraLarge = RoundedCornerShape(20.dp)), // dialogs and sheets
            content = content,
        )
    }
}
