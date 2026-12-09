package app.tus

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private val FieldShape = RoundedCornerShape(6.dp)
private val SliderRingShape = RoundedCornerShape(12.dp)

/** Input on surfaceVariant with an outline edge (3:1) that becomes a 2 dp primary edge on focus. */
@Composable
fun TusTextField(
    label: String,
    hint: String,
    value: String,
    onChange: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        supportingText = { Text(hint) },
        minLines = 3,
        shape = FieldShape,
        colors =
            OutlinedTextFieldDefaults.colors(
                focusedContainerColor = scheme.surfaceVariant,
                unfocusedContainerColor = scheme.surfaceVariant,
                focusedBorderColor = scheme.primary,
                unfocusedBorderColor = scheme.outline,
            ),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * Percentage slider: active track and thumb primary, inactive track outline (stays visible), and the number
 * beside the label so the value is never carried by position alone.
 */
@Composable
fun TusSlider(
    label: String,
    value: Int,
    onChange: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
            Text("$value%", style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            modifier =
                Modifier
                    .tusFocusRing(source, SliderRingShape, scheme.primary)
                    .semantics { contentDescription = label },
            valueRange = 0f..MAX_PCT.toFloat(),
            steps = MAX_PCT / PCT_STEP - 1,
            interactionSource = source,
            colors =
                SliderDefaults.colors(
                    thumbColor = scheme.primary,
                    activeTrackColor = scheme.primary,
                    inactiveTrackColor = scheme.outline,
                ),
        )
    }
}
