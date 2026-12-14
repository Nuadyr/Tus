// Viewing angles, easing and colours for the 3D brain are tuned by eye, so they are plain numbers here.
@file:Suppress("MagicNumber", "TooManyFunctions")

package app.tus

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlin.math.PI

private const val MOVE_MS = 450
private const val FOCUS_ZOOM = 1.45f
private const val MIN_ZOOM = 0.7f
private const val MAX_ZOOM = 3f
private const val TURN_PER_PIXEL = 0.008f
private const val ACCENT = 0xFFE53935L
private const val ACCENT_DEEP = 0xFFB71C1CL
private const val FILLER = 0xFF565660L
private const val PILL = 0x99000000L
private const val GLOW_ALPHA = 0.75f
private const val GLOW_RADIUS = 0.3f
private const val SIDE_PILL_ALPHA = 0.6f

/** Height of the deep centre in model units, a little below the middle of the cerebrum. */
private const val DEEP_Y = -0.02f

private val PanelHeight = 320.dp
private val PanelShape = RoundedCornerShape(12.dp)
private val PanelEdge = 1.dp
private val ChipShape = RoundedCornerShape(8.dp)
private val PillPadX = 6.dp
private val PillPadY = 2.dp

/** The opening view: from behind and a little above, so your left is on the left of the screen. */
private val startView = viewFacing(0f, 0.55f, -1f)

/** A named camera position for the row of view buttons. */
private class ViewPreset(
    val name: String,
    val description: String,
    val view: BrainView,
)

private val presets =
    listOf(
        ViewPreset("Back", "Look from behind", startView),
        ViewPreset("Left", "Look at the left side", viewFacing(-1f, 0.15f, 0f)),
        ViewPreset("Right", "Look at the right side", viewFacing(1f, 0.15f, 0f)),
        ViewPreset("Top", "Look from above", viewFacing(0f, 1f, -0.2f)),
        ViewPreset("Front", "Look from the front", viewFacing(0f, 0.3f, 1f)),
        ViewPreset("Below", "Look from underneath", viewFacing(0f, -1f, -0.3f)),
    )

/** A place for the camera to glide to. A new instance each time, so asking for the same view again still moves. */
private class ViewGoal(
    val view: BrainView,
    val zoom: Float,
)

/** Where the camera is, which area has the writer's attention, and the glide in progress. */
private class BrainCamera {
    var yaw by mutableFloatStateOf(startView.yaw)
    var pitch by mutableFloatStateOf(startView.pitch)
    var zoom by mutableFloatStateOf(1f)
    var goal by mutableStateOf<ViewGoal?>(null)
    var focus by mutableStateOf<BrainArea?>(null)

    fun view() = BrainView(yaw, pitch)

    /** Dragging right turns the near surface to the right, dragging down brings the top towards you. */
    fun drag(
        dx: Float,
        dy: Float,
    ) {
        yaw -= dx * TURN_PER_PIXEL
        pitch = (pitch + dy * TURN_PER_PIXEL).coerceIn(-MAX_PITCH, MAX_PITCH)
    }

    fun pinch(factor: Float) {
        zoom = (zoom * factor).coerceIn(MIN_ZOOM, MAX_ZOOM)
    }

    fun glideTo(
        view: BrainView,
        zoom: Float,
    ) {
        goal = ViewGoal(view, zoom)
    }
}

/** [angle] brought into -half a turn..half a turn, so the camera always takes the short way round. */
private fun shortestTurn(angle: Float): Float {
    val half = PI.toFloat()
    var a = angle % (2f * half)
    if (a > half) a -= 2f * half
    if (a < -half) a += 2f * half
    return a
}

/** The name drawn on the model: the lobe, with L or R for the writer's left or right. */
private fun pillName(area: BrainArea): String =
    when {
        area.id.endsWith("-left") -> "${area.short} L"
        area.id.endsWith("-right") -> "${area.short} R"
        else -> area.short
    }

/** Each area's label as measured text, plain at index 0 and with a tick at index 1. */
private fun labelLayouts(
    measurer: TextMeasurer,
    style: TextStyle,
): Map<BrainArea, List<TextLayoutResult>> =
    BrainArea.entries.filter { !it.legacy }.associateWith { area ->
        listOf(measurer.measure(pillName(area), style), measurer.measure("✓ " + pillName(area), style))
    }

/**
 * Where did you feel the most physical activity? A 3D brain drawn in the app: drag to turn it, pinch to zoom, tap an
 * area to choose it. The tapped area turns to face you and the rest fade back, so your attention stays on it; tap it
 * again to remove it. The brain is split into the lobes of each half, the cerebellum of each half and the brainstem;
 * the deep centre is a button because it cannot be seen from outside. [selected] holds [BrainArea] ids, including any
 * broad head areas (front, top, ...) saved by earlier versions, which are listed so they can be removed.
 */
@Composable
fun BrainPicker(
    selected: List<String>,
    onToggle: (String, Boolean) -> Unit,
    onClear: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val camera = remember { BrainCamera() }
    val chosen = remember(selected) { BrainArea.entries.filter { it.id in selected } }
    val focused = camera.focus?.takeIf { it in chosen }
    var variant by remember { mutableStateOf(BrainVariant.Typical) }
    var seed by remember { mutableStateOf(SeedNetwork.DefaultMode) }
    val overlay = if (variant == BrainVariant.Adhd) seed.spots else emptyList()
    val mesh = remember(variant) { brainMeshFor(variant) }

    val pick by rememberUpdatedState<(BrainArea) -> Unit> { area ->
        if (area in chosen && focused == area) {
            onToggle(area.id, false)
            camera.focus = null
            camera.glideTo(camera.view(), 1f)
        } else {
            if (area !in chosen) onToggle(area.id, true)
            camera.focus = area
            mesh.viewOf(area)?.let { camera.glideTo(it, FOCUS_ZOOM) }
        }
    }

    LaunchedEffect(camera.goal) {
        val target = camera.goal ?: return@LaunchedEffect
        val yaw0 = camera.yaw
        val pitch0 = camera.pitch
        val zoom0 = camera.zoom
        val yaw1 = yaw0 + shortestTurn(target.view.yaw - yaw0)
        animate(0f, 1f, animationSpec = tween(MOVE_MS)) { t, _ ->
            camera.yaw = yaw0 + (yaw1 - yaw0) * t
            camera.pitch = pitch0 + (target.view.pitch - pitch0) * t
            camera.zoom = zoom0 + (target.zoom - zoom0) * t
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Brain activity",
            style = MaterialTheme.typography.titleSmall,
            color = LocalTusColors.current.heading,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            "Where in your head did you feel the most physical activity, such as pressure, tingling, buzzing or " +
                "heat? Drag the brain to turn it and pinch to zoom. Tap an area to choose it and look closer; tap " +
                "it again to remove it. Left and right are your own left and right. To scroll the page, swipe " +
                "beside the brain rather than on it.",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )

        BrainPanel(mesh, overlay, camera, chosen, focused) { pick(it) }

        BrainVariantChip(variant == BrainVariant.Adhd) {
            variant = if (it) BrainVariant.Adhd else BrainVariant.Typical
            camera.focus = null
        }

        if (variant == BrainVariant.Adhd) ConnectivityControls(seed) { seed = it }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            presets.forEach { preset ->
                ViewChip(preset) {
                    camera.focus = null
                    camera.glideTo(preset.view, 1f)
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DeepChip(BrainArea.DEEP in chosen) { onToggle(BrainArea.DEEP.id, it) }
            if (chosen.isNotEmpty()) {
                TextButton(
                    onClick = {
                        camera.focus = null
                        camera.glideTo(camera.view(), 1f)
                        onClear()
                    },
                ) { Text("Clear all") }
            }
        }

        if (focused != null) {
            FocusCard(focused) {
                onToggle(focused.id, false)
                camera.focus = null
                camera.glideTo(camera.view(), 1f)
            }
        }

        ChosenList(chosen) { onToggle(it.id, false) }
    }
}

/** The drawing itself, with drag to turn, pinch to zoom and tap to choose. */
@Composable
private fun BrainPanel(
    mesh: BrainMesh,
    overlay: List<ConnectivitySpot>,
    camera: BrainCamera,
    chosen: List<BrainArea>,
    focused: BrainArea?,
    onPick: (BrainArea) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val renderer = remember(mesh) { BrainRenderer(mesh) }
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = Color.White)
    val labels = remember(measurer, labelStyle) { labelLayouts(measurer, labelStyle) }
    val look =
        BrainLook(
            selected = chosen.toSet(),
            focus = focused,
            background = scheme.surfaceVariant,
            accent = Color(ACCENT),
            filler = Color(FILLER),
        )
    val latestPick by rememberUpdatedState(onPick)

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(PanelHeight)
            .clip(PanelShape)
            .background(scheme.surfaceVariant)
            .border(BorderStroke(PanelEdge, scheme.outlineVariant), PanelShape)
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, gestureZoom, _ ->
                    camera.goal = null
                    camera.drag(pan.x, pan.y)
                    camera.pinch(gestureZoom)
                }
            }.pointerInput(Unit) {
                detectTapGestures { tap -> renderer.hit(tap)?.let { latestPick(it) } }
            }.semantics {
                contentDescription =
                    "Interactive 3D brain. Tap an area to choose it."
            },
    ) {
        renderer.render(this, look, camera.view(), camera.zoom)
        if (BrainArea.DEEP in look.selected) drawDeepGlow(renderer, look.accent)
        drawAreaLabels(renderer, labels, look)
        drawConnectivity(renderer, overlay)
    }
}

/** The deep centre cannot be seen from outside, so when chosen it glows through the model. */
private fun DrawScope.drawDeepGlow(
    renderer: BrainRenderer,
    accent: Color,
) {
    val at = renderer.screenOf(0f, DEEP_Y, 0f)
    val radius = renderer.unitPixels * GLOW_RADIUS
    drawCircle(
        brush =
            Brush.radialGradient(
                colors = listOf(accent.copy(alpha = GLOW_ALPHA), accent.copy(alpha = 0f)),
                center = at,
                radius = radius,
            ),
        radius = radius,
        center = at,
    )
}

/**
 * Names on the model. A chosen area wears a red tag with a tick. While one area has your attention only it and the
 * chosen ones are named, so the picture stays calm.
 */
private fun DrawScope.drawAreaLabels(
    renderer: BrainRenderer,
    labels: Map<BrainArea, List<TextLayoutResult>>,
    look: BrainLook,
) {
    for ((area, layouts) in labels) {
        val ticked = area in look.selected
        val shown = look.focus == null || area == look.focus || ticked
        val at = labelSpot(renderer, area, ticked)
        if (shown && at != null) {
            val fill = if (ticked) Color(ACCENT_DEEP) else Color(PILL)
            val faded = look.focus != null && area != look.focus
            drawPill(layouts[if (ticked) 1 else 0], at, fill, if (faded) SIDE_PILL_ALPHA else 1f)
        }
    }
}

/** Where [area]'s name goes: on its surface, or in the middle for the deep centre (named only once chosen). */
private fun labelSpot(
    renderer: BrainRenderer,
    area: BrainArea,
    ticked: Boolean,
): Offset? =
    when {
        area != BrainArea.DEEP -> renderer.anchor(area)
        ticked -> renderer.screenOf(0f, DEEP_Y, 0f)
        else -> null
    }

private fun DrawScope.drawPill(
    layout: TextLayoutResult,
    centre: Offset,
    fill: Color,
    alpha: Float,
) {
    val width = layout.size.width + 2 * PillPadX.toPx()
    val height = layout.size.height + 2 * PillPadY.toPx()
    drawRoundRect(
        color = fill,
        topLeft = Offset(centre.x - width / 2f, centre.y - height / 2f),
        size = Size(width, height),
        cornerRadius = CornerRadius(height / 2f),
        alpha = alpha,
    )
    drawText(
        layout,
        topLeft = Offset(centre.x - layout.size.width / 2f, centre.y - layout.size.height / 2f),
        alpha = alpha,
    )
}

@Composable
private fun ViewChip(
    preset: ViewPreset,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    AssistChip(
        onClick = onClick,
        label = { Text(preset.name) },
        modifier =
            Modifier
                .tusFocusRing(source, ChipShape, MaterialTheme.colorScheme.primary)
                .semantics { contentDescription = preset.description },
        interactionSource = source,
    )
}

/** Which brain the model shows. More variants can be added here later. */
private enum class BrainVariant { Typical, Adhd }

/** The mesh for a variant. Both use the same shape; the ADHD variant adds a connectivity overlay on top of it. */
private fun brainMeshFor(variant: BrainVariant): BrainMesh =
    when (variant) {
        BrainVariant.Typical -> brainMesh
        BrainVariant.Adhd -> brainMesh
    }

@Composable
private fun BrainVariantChip(
    adhd: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    FilterChip(
        selected = adhd,
        onClick = { onChange(!adhd) },
        label = { Text(if (adhd) "✓ ADHD brain" else "ADHD brain") },
        modifier = Modifier.tusFocusRing(source, ChipShape, MaterialTheme.colorScheme.primary),
        interactionSource = source,
    )
}

@Composable
private fun DeepChip(
    chosen: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    FilterChip(
        selected = chosen,
        onClick = { onChange(!chosen) },
        label = { Text(if (chosen) "✓ Deep inside (centre)" else "Deep inside (centre)") },
        modifier = Modifier.tusFocusRing(source, ChipShape, MaterialTheme.colorScheme.primary),
        interactionSource = source,
    )
}

/** The area that has your attention: what it is, where to feel for it, and a way to take it back. */
@Composable
private fun FocusCard(
    area: BrainArea,
    onRemove: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(scheme.surfaceVariant, PanelShape)
                .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(area.label, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
        if (area.where.isNotEmpty()) {
            Text(area.where, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        TusButton(text = "Remove", onClick = onRemove, style = TusButtonStyle.Outlined)
    }
}

/** Everything chosen, in words, each with its own Remove button. Earlier broad choices are marked as such. */
@Composable
private fun ChosenList(
    chosen: List<BrainArea>,
    onRemove: (BrainArea) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Text("Chosen areas", style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
    if (chosen.isEmpty()) {
        Text("Nothing chosen yet.", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }
    chosen.forEach { area ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (area.legacy) "${area.label} (earlier choice)" else area.label,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = { onRemove(area) },
                modifier = Modifier.semantics { contentDescription = "Remove ${area.label}" },
            ) { Text("Remove") }
        }
    }
}
