package app.tus

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val WheelMaxWidth = 360.dp
private val OptionMinHeight = 56.dp
private val ChosenRule = 2.dp
private val Rule = 1.dp

/** Title plus two lines of definition, kept free so the centred layout stays put as the feeling changes. */
private val DefinitionMinHeight = 68.dp

private val Strengths = listOf(LEVEL_MILD, LEVEL_MODERATE, LEVEL_INTENSE)

/**
 * The daily check-in, shown on the first open of each day: pick the emotion felt most today and how strongly.
 * Tap the wheel, or use the dots (emotion) and the three options under it (strength) with a keyboard or screen reader.
 * [existing] is today's saved check-in when the person comes back to change it.
 */
@Composable
fun CheckInScreen(
    existing: WeekDay?,
    snackbar: SnackbarHostState,
    onSave: (Emotion, Int) -> Unit,
    onSkip: () -> Unit,
) {
    var emotionId by rememberSaveable { mutableStateOf(existing?.emotion) }
    var level by rememberSaveable { mutableStateOf(existing?.level?.takeIf { it > 0 } ?: LEVEL_MODERATE) }
    val emotion = emotionId?.let(::emotionById)
    val changing = existing?.emotion != null
    val haptics = LocalHapticFeedback.current

    BackHandler { onSkip() }

    Scaffold(
        topBar = { TusTopBar(title = "Daily check-in") },
        snackbarHost = { TusSnackbarHost(snackbar) },
    ) { inner ->
        // The content is centred in the space under the top bar and scrolls only when it is taller than that.
        BoxWithConstraints(Modifier.fillMaxSize().padding(inner)) {
            val viewportHeight = maxHeight
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = viewportHeight)
                        .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
            ) {
                Text(
                    "How are you feeling most today?",
                    style = MaterialTheme.typography.titleMedium,
                    color = LocalTusColors.current.heading,
                )
                EmotionWheel(
                    selected = emotion,
                    level = level,
                    onPick = { picked, strength ->
                        if (picked.id != emotionId || strength != level) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        emotionId = picked.id
                        level = strength
                    },
                    modifier = Modifier.widthIn(max = WheelMaxWidth).fillMaxWidth().align(Alignment.CenterHorizontally),
                )
                Text(
                    "Tap the orbit. Outer ring is mild, centre is intense.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                StrengthPicker(emotion, level) { level = it }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TusButton(
                        text = "Save",
                        onClick = { emotion?.let { onSave(it, level) } },
                        enabled = emotion != null,
                    )
                    TusButton(
                        text = if (changing) "Cancel" else "Skip for today",
                        onClick = onSkip,
                        style = TusButtonStyle.Outlined,
                    )
                }
                // Always present, so the layout does not jump when the first emotion is picked.
                Box(Modifier.fillMaxWidth().heightIn(min = DefinitionMinHeight)) {
                    if (emotion != null) {
                        FeelingDefinition(title = emotion.feeling(level), definition = emotion.definition(level))
                    }
                }
            }
        }
    }
}

/** The chosen feeling as a heading, with a one-sentence definition under it. Follows the wheel as it changes. */
@Composable
private fun FeelingDefinition(
    title: String,
    definition: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = LocalTusColors.current.heading,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            definition,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Three text options in a row. The chosen one is bold with a heavier rule under it, so it never relies on colour. */
@Composable
private fun StrengthPicker(
    emotion: Emotion?,
    level: Int,
    onSelect: (Int) -> Unit,
) {
    Row(Modifier.fillMaxWidth().selectableGroup()) {
        Strengths.forEach { value ->
            StrengthOption(
                top = emotion?.feeling(value) ?: strengthLabel(value),
                bottom = if (emotion == null) "" else strengthLabel(value),
                selected = level == value,
                onSelect = { onSelect(value) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StrengthOption(
    top: String,
    bottom: String,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    Column(
        modifier
            .heightIn(min = OptionMinHeight)
            .tusFocusRing(source, MaterialTheme.shapes.small, scheme.onSurface)
            .selectable(
                selected = selected,
                interactionSource = source,
                indication = null,
                role = Role.RadioButton,
                onClick = onSelect,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            top,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
        )
        Text(bottom, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        Box(
            Modifier
                .padding(top = 8.dp)
                .fillMaxWidth()
                .heightIn(min = if (selected) ChosenRule else Rule)
                .background(if (selected) scheme.onSurface else scheme.outline),
        )
    }
}
