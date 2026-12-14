package app.tus

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private const val DEFAULT_MIN_LINES = 3

/** Tick boxes sit in two columns only on a wide screen at normal text size; otherwise one, so labels never squeeze. */
private const val ONE_COLUMN_FONT_SCALE = 1.3f
private const val TWO_COLUMN_MIN_WIDTH_DP = 400
private const val WIDE_COLUMNS = 2

private val FieldShape = RoundedCornerShape(6.dp)
private val SliderRingShape = RoundedCornerShape(12.dp)
private val CheckRowMinHeight = 48.dp
private val CheckGroupEdge = 1.dp

/** Input on surfaceVariant with an outline edge (3:1) that becomes a 2 dp primary edge on focus. */
@Composable
fun TusTextField(
    label: String,
    hint: String,
    value: String,
    onChange: (String) -> Unit,
    minLines: Int = DEFAULT_MIN_LINES,
) {
    val scheme = MaterialTheme.colorScheme
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        supportingText = { Text(hint) },
        minLines = minLines,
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

/**
 * A titled group of tick boxes, for "tick any that apply" questions. Each row is one 48 dp toggle target, so the
 * label and the box act together and a screen reader hears "Label, checkbox, ticked". The box carries the state
 * with a tick mark, never colour alone. Two columns on a wide screen at normal text size, otherwise one.
 */
@Composable
fun TusCheckGroup(
    title: String,
    hint: String,
    options: List<Choice>,
    selected: List<String>,
    onToggle: (id: String, ticked: Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val roomy =
        LocalConfiguration.current.screenWidthDp >= TWO_COLUMN_MIN_WIDTH_DP &&
            LocalDensity.current.fontScale < ONE_COLUMN_FONT_SCALE
    val columns = if (roomy) WIDE_COLUMNS else 1
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = LocalTusColors.current.heading,
            modifier = Modifier.semantics { heading() },
        )
        Text(hint, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .border(BorderStroke(CheckGroupEdge, scheme.outlineVariant), FieldShape)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            options.chunked(columns).forEach { rowOptions ->
                Row(Modifier.fillMaxWidth()) {
                    rowOptions.forEach { option ->
                        CheckRow(
                            label = option.label,
                            checked = option.id in selected,
                            onChange = { onToggle(option.id, it) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (rowOptions.size < columns) {
                        Spacer(Modifier.weight((columns - rowOptions.size).toFloat()))
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    Row(
        modifier
            .heightIn(min = CheckRowMinHeight)
            .tusFocusRing(source, FieldShape, scheme.onSurface)
            .toggleable(
                value = checked,
                interactionSource = source,
                indication = null,
                role = Role.Checkbox,
                onValueChange = onChange,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The box only draws; the row above is the control, so the pair is one target and one announcement.
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            colors =
                CheckboxDefaults.colors(
                    checkedColor = scheme.primary,
                    uncheckedColor = scheme.outline,
                    checkmarkColor = scheme.onPrimary,
                ),
        )
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurface,
            modifier = Modifier.padding(start = 4.dp, end = 8.dp),
        )
    }
}
