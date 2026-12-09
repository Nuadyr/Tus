@file:OptIn(ExperimentalMaterial3Api::class)

package app.tus

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

private const val DISABLED_CONTAINER_ALPHA = 0.12f
private const val DISABLED_CONTENT_ALPHA = 0.38f

private val RingWidth = 2.dp
private val RingGap = 2.dp
private val ButtonHeight = 44.dp
private val OutlinedBorderWidth = 1.dp
private val FabShape = RoundedCornerShape(12.dp)

/**
 * Style guide section 12: a 2 dp ring with a 2 dp gap, shaped like the control, drawn only while the control
 * has focus (keyboard, d-pad, switch access). [color] must reach 3:1 against what is behind the ring.
 */
@Composable
fun Modifier.tusFocusRing(
    source: InteractionSource,
    shape: Shape,
    color: Color,
): Modifier {
    val focused by source.collectIsFocusedAsState()
    if (!focused) return this
    return drawWithContent {
        drawContent()
        val grow = (RingGap + RingWidth / 2).toPx()
        val ringSize = Size(size.width + 2 * grow, size.height + 2 * grow)
        translate(left = -grow, top = -grow) {
            drawOutline(
                outline = shape.createOutline(ringSize, layoutDirection, this),
                color = color,
                style = Stroke(width = RingWidth.toPx()),
            )
        }
    }
}

enum class TusButtonStyle {
    /** The one primary action on a screen. */
    Filled,

    /** Secondary choices and the safe action beside a destructive one. */
    Outlined,

    /** Filled error: only for the final confirm of a destructive action. */
    Danger,
}

/** Section 13: pill button, 44 dp visual height, 48 dp touch target. */
@Composable
fun TusButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: TusButtonStyle = TusButtonStyle.Filled,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val ringColor = if (style == TusButtonStyle.Danger) scheme.error else scheme.primary
    val buttonModifier = modifier.heightIn(min = ButtonHeight).tusFocusRing(source, CircleShape, ringColor)
    when (style) {
        TusButtonStyle.Filled ->
            Button(onClick = onClick, modifier = buttonModifier, enabled = enabled, interactionSource = source) {
                Text(text)
            }
        TusButtonStyle.Danger ->
            Button(
                onClick = onClick,
                modifier = buttonModifier,
                enabled = enabled,
                interactionSource = source,
                colors = ButtonDefaults.buttonColors(containerColor = scheme.error, contentColor = scheme.onError),
            ) { Text(text) }
        TusButtonStyle.Outlined ->
            OutlinedButton(
                onClick = onClick,
                modifier = buttonModifier,
                enabled = enabled,
                interactionSource = source,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.primary),
                border =
                    BorderStroke(
                        width = OutlinedBorderWidth,
                        color =
                            if (enabled) {
                                scheme.outline
                            } else {
                                scheme.onSurface.copy(alpha = DISABLED_CONTAINER_ALPHA)
                            },
                    ),
            ) { Text(text) }
    }
}

/** Text action that sits on the brand bar, so it uses onBrand rather than primary (primary fails there). */
@Composable
fun TusBarTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val onBrand = LocalTusColors.current.onBrand
    val source = remember { MutableInteractionSource() }
    TextButton(
        onClick = onClick,
        modifier = modifier.tusFocusRing(source, CircleShape, onBrand),
        enabled = enabled,
        interactionSource = source,
        colors =
            ButtonDefaults.textButtonColors(
                contentColor = onBrand,
                disabledContentColor = onBrand.copy(alpha = DISABLED_CONTENT_ALPHA),
            ),
    ) { Text(text) }
}

/** Icon-only control: 24 dp glyph in a 48 dp target, content description, and a long-press tooltip. */
@Composable
fun TusIconButton(
    @DrawableRes icon: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val source = remember { MutableInteractionSource() }
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(description) } },
        state = rememberTooltipState(),
        modifier = modifier,
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.tusFocusRing(source, CircleShape, tint),
            colors = IconButtonDefaults.iconButtonColors(contentColor = tint),
            interactionSource = source,
        ) {
            Icon(painter = painterResource(icon), contentDescription = description)
        }
    }
}

/** Section 13: the add button is primary with an onPrimary glyph (primaryContainer is too faint). */
@Composable
fun TusFab(
    @DrawableRes icon: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(description) } },
        state = rememberTooltipState(),
        modifier = modifier,
    ) {
        FloatingActionButton(
            onClick = onClick,
            modifier = Modifier.tusFocusRing(source, FabShape, scheme.primary),
            shape = FabShape,
            containerColor = scheme.primary,
            contentColor = scheme.onPrimary,
            elevation =
                FloatingActionButtonDefaults.elevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp,
                    focusedElevation = 0.dp,
                    hoveredElevation = 0.dp,
                ),
            interactionSource = source,
        ) {
            Icon(painter = painterResource(icon), contentDescription = description)
        }
    }
}
