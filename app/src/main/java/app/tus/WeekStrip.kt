package app.tus

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private val BarWidth = 16.dp
private val BarHeight = 56.dp
private val CellShape = RoundedCornerShape(8.dp)

/**
 * The weekly report: seven slim gauge bars, one per day for the last seven days with today last. A bar fills to
 * the strength and takes the emotion's hue, and the emotion is also named in text under it. It sits above the entries.
 */
@Composable
fun WeekStrip(
    report: WeekReport,
    onEditToday: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("This week", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            report.days.forEachIndexed { index, day ->
                DayBar(day, today = index == report.days.lastIndex, onEditToday, Modifier.weight(1f))
            }
        }
        Text(
            summaryLines(report).joinToString(" "),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurface,
        )
        HorizontalDivider(color = scheme.outlineVariant)
    }
}

@Composable
private fun DayBar(
    day: WeekDay,
    today: Boolean,
    onEditToday: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val emotion = day.emotion?.let(::emotionById)
    val source = remember { MutableInteractionSource() }
    val press =
        if (today) {
            Modifier.clickable(
                interactionSource = source,
                indication = LocalIndication.current,
                onClickLabel = "Change today's check-in",
                role = Role.Button,
                onClick = onEditToday,
            )
        } else {
            Modifier
        }
    Column(
        modifier
            .tusFocusRing(source, CellShape, scheme.onSurface)
            .then(press)
            .padding(vertical = 4.dp)
            .clearAndSetSemantics { contentDescription = cellDescription(day, emotion, today) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            if (today) "Today" else weekdayShort(day.date),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (today) FontWeight.Bold else FontWeight.Normal,
            color = if (today) scheme.onSurface else scheme.onSurfaceVariant,
            maxLines = 1,
        )
        Box(Modifier.width(BarWidth).height(BarHeight).border(1.dp, scheme.outline, CircleShape)) {
            if (emotion != null) {
                val fraction = day.level.coerceIn(LEVEL_MILD, LEVEL_INTENSE) / LEVEL_INTENSE.toFloat()
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .fillMaxHeight(fraction)
                        .background(emotion.hue, CircleShape)
                        .border(1.dp, scheme.outline, CircleShape),
                )
            }
        }
        Text(
            emotion?.short ?: "-",
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurface,
            maxLines = 1,
        )
    }
}

private fun cellDescription(
    day: WeekDay,
    emotion: Emotion?,
    today: Boolean,
): String {
    val name = if (today) "Today, ${dateMedium(day.date)}" else dateMedium(day.date)
    val what =
        if (emotion == null) {
            "no check-in"
        } else {
            "${emotion.label}, ${strengthLabel(day.level).lowercase()}"
        }
    return if (today) "$name: $what. Double tap to change." else "$name: $what"
}

private fun daysText(count: Int): String = if (count == 1) "1 day" else "$count days"

private fun summaryLines(report: WeekReport): List<String> {
    if (report.checkedIn == 0) return listOf("No check-ins yet. Your week fills in as you check in each day.")
    val lines = mutableListOf("Checked in on ${report.checkedIn} of ${report.days.size} days.")
    val top = report.topEmotion?.let(::emotionById)
    if (top != null) lines += "Most often: ${top.label} (${daysText(report.topEmotionDays)})."
    report.averageLevel?.let { lines += "Average strength: ${strengthLabel(it.roundToInt())}." }
    return lines
}
