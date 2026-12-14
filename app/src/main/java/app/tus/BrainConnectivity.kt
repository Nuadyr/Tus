// Approximate positions on the model, so most numbers here are placement, not named quantities.
@file:Suppress("MagicNumber")

package app.tus

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.sqrt

/*
 * The ADHD view: where resting-state functional connectivity differs between people with and without ADHD, from the
 * meta-analysis by Gao and colleagues (Psychological Medicine, 2019: 21 studies, 700 people with ADHD, 580 without).
 * This is how strongly regions' resting activity is linked, not their size or shape. Each finding belongs to a seed
 * network (the network the connections were measured from), so the view is chosen by seed network.
 */

private val Stronger = Color(0xFFFFB300)
private val Weaker = Color(0xFF26C6DA)
private val DotEdge = Color.White
private val ControlShape = RoundedCornerShape(8.dp)

private const val DOT_RADIUS = 0.055f
private const val EDGE_GROWTH = 1.3f
private const val RING_WIDTH = 0.35f
private const val FACING_MARGIN = 0.15f
private const val HALF_WIDTH = 0.80f
private const val HALF_HEIGHT = 0.70f
private const val MIDDLE_GAP = 0.03f
private const val LOW_FLATTEN = 0.6f
private const val SKIN = 1.02f

private val sides = floatArrayOf(-1f, 1f)

/** One finding: a region and whether its connection to the seed network is [stronger] or weaker in ADHD. */
internal class ConnectivitySpot(
    val name: String,
    val stronger: Boolean,
    val inside: Boolean,
    private val x: Float,
    private val y: Float,
    private val z: Float,
    private val nx: Float,
    private val ny: Float,
    private val nz: Float,
) {
    /** Model-space x, y, z of this spot on the hemisphere at [side] (-1 left, +1 right). */
    fun at(side: Float): Triple<Float, Float, Float> = Triple(side * x, y, z)

    /** The outward direction at [at], used to tell whether it faces the camera. */
    fun outward(side: Float): Triple<Float, Float, Float> = Triple(side * nx, ny, nz)
}

/** A spot on the outside of the cerebrum, given by a direction from its centre (x outward, y up, z to the front). */
private fun surface(
    name: String,
    stronger: Boolean,
    dx: Float,
    dy: Float,
    dz: Float,
): ConnectivitySpot {
    val len = sqrt(dx * dx + dy * dy + dz * dz)
    val ux = dx / len
    val uy = dy / len
    val uz = dz / len
    val height = HALF_HEIGHT * uy * (if (uy < 0f) LOW_FLATTEN else 1f)
    val gx = ux / HALF_WIDTH
    val gy = uy / HALF_HEIGHT
    val glen = sqrt(gx * gx + gy * gy + uz * uz)
    return ConnectivitySpot(
        name = name,
        stronger = stronger,
        inside = false,
        x = (MIDDLE_GAP + HALF_WIDTH * ux) * SKIN,
        y = height * SKIN,
        z = uz * SKIN,
        nx = gx / glen,
        ny = gy / glen,
        nz = uz / glen,
    )
}

/** A spot inside the brain, at model position ([x] outward from the middle, [y], [z]); drawn as a ring. */
private fun inside(
    name: String,
    stronger: Boolean,
    x: Float,
    y: Float,
    z: Float,
): ConnectivitySpot =
    ConnectivitySpot(
        name = name,
        stronger = stronger,
        inside = true,
        x = x,
        y = y,
        z = z,
        nx = 0f,
        ny = 0f,
        nz = 0f,
    )

/** The network the connections were measured from. */
internal enum class SeedNetwork(
    val label: String,
    val spots: List<ConnectivitySpot>,
) {
    DefaultMode(
        "Default mode",
        listOf(
            surface("Supramarginal and angular gyri", true, 0.85f, 0.35f, -0.40f),
            surface("Superior temporal gyrus", true, 0.88f, -0.35f, 0.25f),
            surface("Middle frontal gyrus", false, 0.55f, 0.65f, 0.52f),
            inside("Subcallosal cortex (inside)", false, 0.06f, -0.12f, 0.45f),
        ),
    ),
    Frontoparietal(
        "Frontoparietal",
        listOf(
            inside("Caudate (inside)", true, 0.14f, 0.15f, 0.20f),
            surface("Orbitofrontal cortex", true, 0.30f, -0.55f, 0.78f),
            surface("Precentral gyrus", false, 0.45f, 0.85f, 0.05f),
            inside("Insula (inside)", false, 0.55f, -0.15f, 0.15f),
            inside("Putamen (inside)", false, 0.30f, -0.02f, 0.10f),
        ),
    ),
    Affective(
        "Affective",
        listOf(
            surface("Middle frontal gyrus", true, 0.55f, 0.65f, 0.52f),
            surface("Dorsolateral prefrontal cortex", true, 0.70f, 0.45f, 0.55f),
        ),
    ),
}

/** Draws the findings for the chosen seed network on both sides of the model; spots inside show as rings. */
internal fun DrawScope.drawConnectivity(
    renderer: BrainRenderer,
    spots: List<ConnectivitySpot>,
) {
    val radius = renderer.unitPixels * DOT_RADIUS
    for (spot in spots) {
        val colour = if (spot.stronger) Stronger else Weaker
        for (side in sides) {
            val (x, y, z) = spot.at(side)
            val (nx, ny, nz) = spot.outward(side)
            if (!spot.inside && !renderer.faces(nx, ny, nz, FACING_MARGIN)) continue
            val centre = renderer.screenOf(x, y, z)
            if (spot.inside) {
                drawCircle(colour, radius, centre, style = Stroke(width = radius * RING_WIDTH))
            } else {
                drawCircle(DotEdge, radius * EDGE_GROWTH, centre)
                drawCircle(colour, radius, centre)
            }
        }
    }
}

private fun names(
    spots: List<ConnectivitySpot>,
    stronger: Boolean,
): String =
    spots
        .filter { it.stronger == stronger }
        .joinToString(", ") { it.name }
        .ifEmpty { "none found" }

/** The seed-network chooser, what the colours mean for the chosen one, and where the findings come from. */
@Composable
internal fun ConnectivityControls(
    seed: SeedNetwork,
    onSeed: (SeedNetwork) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Connections measured from", style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SeedNetwork.entries.forEach { option ->
                val source = remember { MutableInteractionSource() }
                FilterChip(
                    selected = option == seed,
                    onClick = { onSeed(option) },
                    label = { Text(option.label) },
                    modifier = Modifier.tusFocusRing(source, ControlShape, scheme.primary),
                    interactionSource = source,
                )
            }
        }
        Text(
            "Stronger in ADHD (orange): " + names(seed.spots, true),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurface,
        )
        Text(
            "Weaker in ADHD (blue): " + names(seed.spots, false),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurface,
        )
        Text(
            "Group averages from a meta-analysis of 21 studies (700 people with ADHD, 580 without; Gao and others, " +
                "2019). This shows how strongly regions' resting activity is linked, not their size or shape. " +
                "Positions are approximate and drawn on both sides, and individual brains vary a lot.",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
    }
}
