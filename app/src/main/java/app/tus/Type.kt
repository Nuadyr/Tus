package app.tus

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

private val material = Typography()

/**
 * Style guide section 6. Title Large / Medium / Small use the platform serif at weight 600; everything else keeps
 * the Material 3 sans (whose sizes, line heights and label weights already match the guide's scale).
 * The optional branded pair (Fraunces / Atkinson Hyperlegible) is not bundled.
 */
val tusTypography =
    material.copy(
        titleLarge = material.titleLarge.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold),
        titleMedium = material.titleMedium.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold),
        titleSmall = material.titleSmall.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold),
    )
