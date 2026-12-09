package app.tus

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private const val FULL_TURN = 360f
private const val RADIANS_TO_DEGREES = 57.29578f
private const val DEGREES_TO_RADIANS = 0.017453292f

// Rings as fractions of the orbit radius: outside the middle ring is mild, then moderate, then intense.
private const val RING_MODERATE = 0.7f
private const val RING_INTENSE = 0.4f
private const val REACH = 1.15f
private const val GUIDE_ALPHA = 0.5f
private const val PIN_LINE_ALPHA = 0.6f

private val SectorDegrees = FULL_TURN / Emotion.entries.size
private val WheelPadding = 36.dp
private val TargetSize = 48.dp
private val NodeRadius = 6.dp
private val ChosenNodeRadius = 9.dp
private val PinRadius = 8.dp
private val LabelGap = 20.dp
private val Hairline = 1.dp
private val PinEdge = 2.dp

private class WheelGeometry(
    val centre: Offset,
    val radius: Float,
)

private fun wheelGeometry(
    width: Float,
    height: Float,
    padding: Float,
): WheelGeometry = WheelGeometry(Offset(width / 2, height / 2), minOf(width, height) / 2 - padding)

/** The point [fraction] of the orbit radius out along the ray at [angle] degrees (0 is the right, clockwise). */
private fun pointOnRay(
    geometry: WheelGeometry,
    angle: Float,
    fraction: Float,
): Offset {
    val radians = angle * DEGREES_TO_RADIANS
    val distance = geometry.radius * fraction
    return Offset(geometry.centre.x + cos(radians) * distance, geometry.centre.y + sin(radians) * distance)
}

/** The ring a strength sits on: the pin lands on the outer edge of its band. */
private fun ringFor(level: Int): Float =
    when (level) {
        LEVEL_MILD -> 1f
        LEVEL_MODERATE -> RING_MODERATE
        else -> RING_INTENSE
    }

/** Which emotion and strength a tap means: the angle picks the emotion, the distance from the centre the strength. */
private fun pickAt(
    tap: Offset,
    geometry: WheelGeometry,
): Pair<Emotion, Int>? {
    val dx = tap.x - geometry.centre.x
    val dy = tap.y - geometry.centre.y
    val distance = hypot(dx, dy)
    if (distance > geometry.radius * REACH) return null
    val degrees = atan2(dy, dx) * RADIANS_TO_DEGREES
    val sector = ((degrees + SectorDegrees / 2 + FULL_TURN) % FULL_TURN / SectorDegrees).toInt()
    val level =
        when {
            distance < geometry.radius * RING_INTENSE -> LEVEL_INTENSE
            distance < geometry.radius * RING_MODERATE -> LEVEL_MODERATE
            else -> LEVEL_MILD
        }
    return Emotion.entries[sector % Emotion.entries.size] to level
}

private fun DrawScope.drawOrbit(
    geometry: WheelGeometry,
    colour: Color,
) {
    val line = Stroke(width = Hairline.toPx())
    listOf(1f, RING_MODERATE, RING_INTENSE).forEach { ring ->
        drawCircle(color = colour, radius = geometry.radius * ring, center = geometry.centre, style = line)
    }
}

private fun DrawScope.drawNode(
    geometry: WheelGeometry,
    emotion: Emotion,
    chosen: Boolean,
    outline: Color,
) {
    val at = pointOnRay(geometry, emotion.ordinal * SectorDegrees, 1f)
    val radius = (if (chosen) ChosenNodeRadius else NodeRadius).toPx()
    drawCircle(color = emotion.hue, radius = radius, center = at)
    drawCircle(color = outline, radius = radius, center = at, style = Stroke(width = Hairline.toPx()))
}

/**
 * A minimal emotion wheel: eight dots on a thin orbit, and three rings for strength (outer is mild, the centre is
 * intense). Tap anywhere to drop a pin: the angle picks the emotion, the ring picks the strength, and the middle
 * names the feeling. The dots are also real radio buttons (48 dp targets) so keyboard and screen readers can pick
 * the emotion; the strength is picked with the three options under the wheel.
 */
@Composable
fun EmotionWheel(
    selected: Emotion?,
    level: Int,
    onPick: (Emotion, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val codeStyle = MaterialTheme.typography.labelSmall
    val feelingStyle = MaterialTheme.typography.titleSmall
    val strengthStyle = MaterialTheme.typography.labelSmall
    val latestPick by rememberUpdatedState(onPick)
    val pin by animateFloatAsState(
        targetValue = ringFor(level),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "pin",
    )

    BoxWithConstraints(modifier.aspectRatio(1f)) {
        val centre = maxWidth / 2
        val orbit = centre - WheelPadding

        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { tap ->
                        val geometry = wheelGeometry(size.width.toFloat(), size.height.toFloat(), WheelPadding.toPx())
                        pickAt(tap, geometry)?.let { (emotion, strength) -> latestPick(emotion, strength) }
                    }
                }.clearAndSetSemantics {},
        ) {
            val geometry = wheelGeometry(size.width, size.height, WheelPadding.toPx())
            drawOrbit(geometry, scheme.outline.copy(alpha = GUIDE_ALPHA))
            Emotion.entries.forEach { emotion ->
                val chosen = emotion == selected
                drawNode(geometry, emotion, chosen, scheme.outline)
                val colour = if (chosen) scheme.onSurface else scheme.onSurfaceVariant
                val code = measurer.measure(emotion.short, codeStyle.copy(color = colour))
                val at = pointOnRay(geometry, emotion.ordinal * SectorDegrees, 1f + LabelGap.toPx() / geometry.radius)
                drawText(code, topLeft = Offset(at.x - code.size.width / 2f, at.y - code.size.height / 2f))
            }
            if (selected != null) {
                val angle = selected.ordinal * SectorDegrees
                val pinAt = pointOnRay(geometry, angle, pin)
                drawLine(
                    color = scheme.onSurface.copy(alpha = PIN_LINE_ALPHA),
                    start = pointOnRay(geometry, angle, 1f),
                    end = pinAt,
                    strokeWidth = Hairline.toPx(),
                )
                drawCircle(color = selected.hue, radius = PinRadius.toPx(), center = pinAt)
                drawCircle(
                    color = scheme.onSurface,
                    radius = PinRadius.toPx(),
                    center = pinAt,
                    style = Stroke(width = PinEdge.toPx()),
                )
            }
            val feeling =
                measurer.measure(
                    selected?.feeling(level) ?: "Pick one",
                    feelingStyle.copy(color = scheme.onSurface),
                )
            val strength =
                measurer.measure(
                    if (selected == null) "" else strengthLabel(level),
                    strengthStyle.copy(color = scheme.onSurfaceVariant),
                )
            val top = geometry.centre.y - (feeling.size.height + strength.size.height) / 2f
            drawText(feeling, topLeft = Offset(geometry.centre.x - feeling.size.width / 2f, top))
            drawText(
                strength,
                topLeft = Offset(geometry.centre.x - strength.size.width / 2f, top + feeling.size.height),
            )
        }

        Box(Modifier.fillMaxSize().selectableGroup()) {
            Emotion.entries.forEach { emotion ->
                val radians = emotion.ordinal * SectorDegrees * DEGREES_TO_RADIANS
                EmotionTarget(
                    emotion = emotion,
                    selected = emotion == selected,
                    onSelect = { onPick(emotion, level) },
                    modifier =
                        Modifier.offset(
                            x = centre + orbit * cos(radians) - TargetSize / 2,
                            y = centre + orbit * sin(radians) - TargetSize / 2,
                        ),
                )
            }
        }
    }
}

/** An invisible 48 dp radio button over a dot: it is what keyboard focus, TalkBack and switch access reach. */
@Composable
private fun EmotionTarget(
    emotion: Emotion,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(TargetSize)
            .tusFocusRing(source, CircleShape, MaterialTheme.colorScheme.onSurface)
            .selectable(
                selected = selected,
                interactionSource = source,
                indication = null,
                role = Role.RadioButton,
                onClick = onSelect,
            ).semantics { contentDescription = emotion.label },
    )
}
