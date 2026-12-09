package app.tus

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlin.math.pow

// WCAG relative luminance weights and the sRGB transfer curve.
private const val LUMA_RED = 0.2126f
private const val LUMA_GREEN = 0.7152f
private const val LUMA_BLUE = 0.0722f
private const val SRGB_TO_LINEAR_CUTOFF = 0.04045f
private const val LINEAR_TO_SRGB_CUTOFF = 0.0031308f
private const val SRGB_SLOPE = 12.92f
private const val SRGB_OFFSET = 0.055f
private const val SRGB_SCALE = 1.055f
private const val SRGB_GAMMA = 2.4f

private val BarHeight = 10.dp
private val BarEdgeWidth = 1.dp

private fun toLinear(channel: Float): Float =
    if (channel <= SRGB_TO_LINEAR_CUTOFF) {
        channel / SRGB_SLOPE
    } else {
        ((channel + SRGB_OFFSET) / SRGB_SCALE).pow(SRGB_GAMMA)
    }

private fun toSrgb(linear: Float): Float =
    if (linear <= LINEAR_TO_SRGB_CUTOFF) {
        linear * SRGB_SLOPE
    } else {
        SRGB_SCALE * linear.pow(1f / SRGB_GAMMA) - SRGB_OFFSET
    }

/**
 * A colour with the hue of [base] whose WCAG relative luminance is [luminance] (0 = black, 1 = white).
 * Darker targets scale the base down in linear light; lighter targets mix it towards white.
 */
fun colourWithLuminance(
    base: Color,
    luminance: Float,
): Color {
    val target = luminance.coerceIn(0f, 1f)
    val red = toLinear(base.red)
    val green = toLinear(base.green)
    val blue = toLinear(base.blue)
    val baseLuminance = LUMA_RED * red + LUMA_GREEN * green + LUMA_BLUE * blue
    return if (target <= baseLuminance) {
        val scale = if (baseLuminance > 0f) target / baseLuminance else 0f
        Color(toSrgb(red * scale), toSrgb(green * scale), toSrgb(blue * scale))
    } else {
        val mix = (target - baseLuminance) / (1f - baseLuminance)
        Color(
            toSrgb((red + mix * (1f - red)).coerceIn(0f, 1f)),
            toSrgb((green + mix * (1f - green)).coerceIn(0f, 1f)),
            toSrgb((blue + mix * (1f - blue)).coerceIn(0f, 1f)),
        )
    }
}

/**
 * Percentage bar for the entry list. The fill's luminance equals the percentage, so 0% is black and 100% is
 * white. Both the track and the fill carry an outline, so the bar and its length stay visible at any luminance.
 * The text beside it states the value, so the bar is hidden from screen readers.
 */
@Composable
fun PctBar(
    pct: Int,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val fraction = (pct / MAX_PCT.toFloat()).coerceIn(0f, 1f)
    val edge = BorderStroke(BarEdgeWidth, scheme.outline)
    Box(
        modifier
            .height(BarHeight)
            .clip(CircleShape)
            .background(scheme.surface)
            .border(edge, CircleShape)
            .clearAndSetSemantics {},
    ) {
        if (fraction > 0f) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction)
                    .clip(CircleShape)
                    .background(colourWithLuminance(scheme.primary, fraction))
                    .border(edge, CircleShape),
            )
        }
    }
}
