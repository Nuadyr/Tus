package app.tus

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlin.math.cos
import kotlin.math.sin

private const val SCRIM_ALPHA = 0.56f
private const val OPEN_MILLIS = 220
private const val START_SCALE = 0.9f
private const val START_TURN_DEGREES = -30f

private const val HEX_SIDES = 6
private const val HEX_TOP_DEGREES = -90.0
private const val HEX_STEP_DEGREES = 60.0
private const val HEX_RADIUS_FRACTION = 0.34f
private const val HEX_CORNER_FRACTION = 0.28f
private const val ICON_FRACTION = 0.375f

/** Emphasised decelerate, the curve the guide names for the iris open. */
private val EmphasizedDecelerate = CubicBezierEasing(a = 0.05f, b = 0.7f, c = 0.1f, d = 1f)

private val BadgeSize = 64.dp
private val BadgeRing = 1.5.dp
private val DialogMaxWidth = 360.dp
private val DialogEdge = 1.dp
private val DialogElevation = 3.dp

/** Section 15 tones. Success is left out until the guide defines its container colours. */
enum class DialogTone { Brand, Danger }

/**
 * The iris badge: a thin ring (the lens) around a rounded hexagon (the aperture), one per modal.
 * [turn] rotates the hexagon in degrees; the dialog animates it from -30 to 0 as it opens.
 */
@Composable
fun IrisBadge(
    @DrawableRes icon: Int,
    tone: DialogTone,
    modifier: Modifier = Modifier,
    badgeSize: Dp = BadgeSize,
    turn: Float = 0f,
) {
    val scheme = MaterialTheme.colorScheme
    val container = if (tone == DialogTone.Danger) scheme.errorContainer else scheme.primaryContainer
    val onContainer = if (tone == DialogTone.Danger) scheme.onErrorContainer else scheme.onPrimaryContainer
    val ring = scheme.outlineVariant
    Box(modifier.size(badgeSize), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val strokeWidth = BadgeRing.toPx()
            drawCircle(color = ring, radius = (size.minDimension - strokeWidth) / 2, style = Stroke(strokeWidth))
            val radius = size.minDimension * HEX_RADIUS_FRACTION
            val hexagon = roundedHexagon(center, radius, radius * HEX_CORNER_FRACTION)
            rotate(degrees = turn) { drawPath(path = hexagon, color = container) }
        }
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = onContainer,
            modifier = Modifier.size(badgeSize * ICON_FRACTION),
        )
    }
}

private fun roundedHexagon(
    center: Offset,
    radius: Float,
    corner: Float,
): Path {
    val points =
        List(HEX_SIDES) { i ->
            val angle = Math.toRadians(HEX_TOP_DEGREES + i * HEX_STEP_DEGREES)
            Offset(center.x + radius * cos(angle).toFloat(), center.y + radius * sin(angle).toFloat())
        }
    return Path().apply {
        points.forEachIndexed { i, point ->
            val before = pointToward(point, points[(i + HEX_SIDES - 1) % HEX_SIDES], corner)
            val after = pointToward(point, points[(i + 1) % HEX_SIDES], corner)
            if (i == 0) moveTo(before.x, before.y) else lineTo(before.x, before.y)
            quadraticBezierTo(point.x, point.y, after.x, after.y)
        }
        close()
    }
}

private fun pointToward(
    from: Offset,
    to: Offset,
    distance: Float,
): Offset {
    val delta = to - from
    return from + delta * (distance / delta.getDistance())
}

/**
 * Section 15: scrim of brand ink at 56%, surfaceContainerHigh card with a 20 dp radius, 1 dp outlineVariant
 * edge and elevation 3. Opens like an aperture (scale 0.9 to 1, fade, badge turns 30 degrees, 220 ms).
 * Scrim tap and Back dismiss; [actions] holds the full-width pill buttons.
 */
@Composable
fun TusDialog(
    tone: DialogTone,
    @DrawableRes icon: Int,
    title: String,
    body: String,
    onDismiss: () -> Unit,
    actions: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // The window dim is replaced by the brand-ink scrim below.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0f) }

        val open = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            open.animateTo(1f, tween(durationMillis = OPEN_MILLIS, easing = EmphasizedDecelerate))
        }

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = SCRIM_ALPHA))
                    .pointerInput(Unit) { detectTapGestures { onDismiss() } }
                    .safeDrawingPadding()
                    .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier =
                    Modifier
                        .widthIn(max = DialogMaxWidth)
                        .pointerInput(Unit) { detectTapGestures { } }
                        .graphicsLayer {
                            val scale = START_SCALE + (1f - START_SCALE) * open.value
                            scaleX = scale
                            scaleY = scale
                            alpha = open.value
                        },
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 0.dp,
                shadowElevation = DialogElevation,
                border = BorderStroke(DialogEdge, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    IrisBadge(icon = icon, tone = tone, turn = START_TURN_DEGREES * (1f - open.value))
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                        color = LocalTusColors.current.heading,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(24.dp))
                    actions()
                }
            }
        }
    }
}

/** Destructive confirm: a pair side by side, safe action on the left, filled error on the right. */
@Composable
fun DeleteEntryDialog(
    onDelete: () -> Unit,
    onCancel: () -> Unit,
) {
    TusDialog(
        tone = DialogTone.Danger,
        icon = R.drawable.tus_ic_delete,
        title = "Delete this entry?",
        body = "This can't be undone. The entry is removed from this device.",
        onDismiss = onCancel,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TusButton("Cancel", onCancel, Modifier.weight(1f), TusButtonStyle.Outlined)
            TusButton("Delete", onDelete, Modifier.weight(1f), TusButtonStyle.Danger)
        }
    }
}

/** Neutral confirm: the safe action is the filled one, so the buttons stack with it on top. */
@Composable
fun DiscardChangesDialog(
    onDiscard: () -> Unit,
    onKeepEditing: () -> Unit,
) {
    TusDialog(
        tone = DialogTone.Brand,
        icon = R.drawable.tus_ic_edit,
        title = "Discard changes?",
        body = "Your edits to this entry haven't been saved yet.",
        onDismiss = onKeepEditing,
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TusButton("Keep editing", onKeepEditing, Modifier.fillMaxWidth(), TusButtonStyle.Filled)
            TusButton("Discard", onDiscard, Modifier.fillMaxWidth(), TusButtonStyle.Outlined)
        }
    }
}
