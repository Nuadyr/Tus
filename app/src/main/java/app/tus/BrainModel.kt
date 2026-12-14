// The brain is drawn from a few hundred flat facets, so most numbers here are shape and light, not named quantities.
@file:Suppress("MagicNumber", "LongParameterList", "TooManyFunctions")

package app.tus

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * A small software 3D engine, just enough for one model. Space is x to the writer's right, y up, z to the front of
 * the head. The brain is two cerebral hemispheres (each cut into four lobes), two halves of the cerebellum, the
 * brainstem, and a dark filler in the groove between the hemispheres. Each piece is a grid of four-cornered facets
 * that knows which BrainArea it belongs to, so what you see is exactly what a tap hits.
 */

private const val NO_AREA = -1
private const val NO_FACET = -1
internal const val MAX_PITCH = 1.48f
private const val FLAT_LIMIT = 1e-3f

private val areaCount = BrainArea.entries.size

/** Which way the camera looks: [yaw] turns about the vertical axis, [pitch] tilts it up (positive) or down. */
internal class BrainView(
    val yaw: Float,
    val pitch: Float,
)

/** The turn and tilt that bring the direction ([dx], [dy], [dz]) face-on to the camera. */
internal fun viewFacing(
    dx: Float,
    dy: Float,
    dz: Float,
): BrainView {
    val flat = hypot(dx, dz)
    val yaw = if (flat < FLAT_LIMIT) 0f else atan2(dx, -dz)
    val pitch = atan2(dy, flat).coerceIn(-MAX_PITCH, MAX_PITCH)
    return BrainView(yaw, pitch)
}

/**
 * The finished model. Every facet has four corners ([corners]), an outward [normal] and a [centre] (three floats
 * each), a surface [texture] value in -1..1 for a little relief, and the index of its BrainArea ([areaIndex], or
 * [NO_AREA] for the filler).
 */
internal class BrainMesh(
    val x: FloatArray,
    val y: FloatArray,
    val z: FloatArray,
    val corners: IntArray,
    val areaIndex: IntArray,
    val normal: FloatArray,
    val centre: FloatArray,
    val texture: FloatArray,
) {
    val facets: Int get() = areaIndex.size

    private val centroid = FloatArray(areaCount * 3)

    /** For each area, the facet nearest the middle of that area: where its label and tick sit. */
    val anchor = IntArray(areaCount) { NO_FACET }

    init {
        findCentroids()
        findAnchors()
    }

    /**
     * The view that turns [area] face-on, or null for an area that is not drawn (deep inside, earlier choices). The
     * tilt is eased to 60% so a lobe low on the side is seen from the side, not from underneath.
     */
    fun viewOf(area: BrainArea): BrainView? {
        if (anchor[area.ordinal] == NO_FACET) return null
        val at = area.ordinal * 3
        return viewFacing(centroid[at], centroid[at + 1] * 0.6f, centroid[at + 2])
    }

    private fun findCentroids() {
        val counts = IntArray(areaCount)
        for (f in 0 until facets) {
            val a = areaIndex[f]
            if (a == NO_AREA) continue
            counts[a]++
            for (axis in 0..2) centroid[a * 3 + axis] += centre[f * 3 + axis]
        }
        for (a in 0 until areaCount) {
            for (axis in 0..2) {
                if (counts[a] > 0) centroid[a * 3 + axis] /= counts[a]
            }
        }
    }

    private fun findAnchors() {
        val best = FloatArray(areaCount) { Float.MAX_VALUE }
        for (f in 0 until facets) {
            val a = areaIndex[f]
            if (a == NO_AREA) continue
            var d = 0f
            for (axis in 0..2) {
                val off = centre[f * 3 + axis] - centroid[a * 3 + axis]
                d += off * off
            }
            if (d < best[a]) {
                best[a] = d
                anchor[a] = f
            }
        }
    }
}

/** Collects vertices and facets while the model is built. */
private class MeshBuilder {
    private val xs = ArrayList<Float>()
    private val ys = ArrayList<Float>()
    private val zs = ArrayList<Float>()
    private val corners = ArrayList<Int>()
    private val areas = ArrayList<Int>()
    private val normals = ArrayList<Float>()
    private val centres = ArrayList<Float>()
    private val textures = ArrayList<Float>()

    val vertexCount: Int get() = xs.size

    fun vertex(
        x: Float,
        y: Float,
        z: Float,
    ) {
        xs.add(x)
        ys.add(y)
        zs.add(z)
    }

    /** A facet over four vertices, with its normal pointing away from the point ([ox], [oy], [oz]). */
    fun facet(
        a: Int,
        b: Int,
        c: Int,
        d: Int,
        area: BrainArea?,
        ox: Float,
        oy: Float,
        oz: Float,
        texture: Float,
    ) {
        val mx = (xs[a] + xs[b] + xs[c] + xs[d]) / 4f
        val my = (ys[a] + ys[b] + ys[c] + ys[d]) / 4f
        val mz = (zs[a] + zs[b] + zs[c] + zs[d]) / 4f
        val nx = mx - ox
        val ny = my - oy
        val nz = mz - oz
        val len = max(sqrt(nx * nx + ny * ny + nz * nz), FLAT_LIMIT)
        corners.addAll(listOf(a, b, c, d))
        areas.add(area?.ordinal ?: NO_AREA)
        normals.addAll(listOf(nx / len, ny / len, nz / len))
        centres.addAll(listOf(mx, my, mz))
        textures.add(texture)
    }

    fun build() =
        BrainMesh(
            x = xs.toFloatArray(),
            y = ys.toFloatArray(),
            z = zs.toFloatArray(),
            corners = corners.toIntArray(),
            areaIndex = areas.toIntArray(),
            normal = normals.toFloatArray(),
            centre = centres.toFloatArray(),
            texture = textures.toFloatArray(),
        )
}

/** One half-ellipsoid, flat on the side that faces the middle of the head, at [sign] (-1 left, +1 right). */
private class HalfShape(
    val sign: Float,
    val cx: Float,
    val cy: Float,
    val cz: Float,
    val rx: Float,
    val ry: Float,
    val rz: Float,
    val flat: Float,
    val relief: Float,
    val cerebrum: Boolean,
)

private enum class Lobe { Frontal, Parietal, Temporal, Occipital }

private fun unit(v: Float): Float = v.coerceIn(0f, 1f)

/** The lateral (Sylvian) fissure: height on the side of the brain, in -1..1 units, at front-to-back position [uz]. */
private fun fissureY(uz: Float): Float = -0.12f - 0.35f * uz

/** Which lobe the point ([uy], [uz]) of a hemisphere (height and front-to-back, each -1..1) falls in. */
private fun lobeAt(
    uy: Float,
    uz: Float,
): Lobe {
    val belowFissure = uy < fissureY(uz)
    return when {
        belowFissure && uz > 0.62f -> Lobe.Frontal
        belowFissure -> if (uz < -0.55f) Lobe.Occipital else Lobe.Temporal
        uz > 0.15f - 0.30f * uy -> Lobe.Frontal
        uz > -0.48f -> Lobe.Parietal
        else -> Lobe.Occipital
    }
}

/** The region of a lobe at height [y] and front-to-back [z]. Boundaries are approximations on a smooth model. */
private fun regionAt(
    lobe: BrainArea,
    y: Float,
    z: Float,
): BrainArea {
    val uy = if (y < 0f) y / (0.70f * 0.60f) else y / 0.70f
    val name =
        when (lobe.name.substringBefore('_')) {
            "FRONTAL" -> frontalRegion(uy, z)
            "PARIETAL" -> parietalRegion(uy, z)
            "TEMPORAL" -> temporalRegion(fissureY(z) - uy)
            "OCCIPITAL" -> if (uy >= 0f) "UPPER" else "LOWER"
            else -> return lobe
        }
    return BrainArea.valueOf("${name}_${lobe.name}")
}

private fun frontalRegion(
    uy: Float,
    uz: Float,
): String =
    when {
        uy < -0.15f -> "ORBITOFRONTAL"
        uz < 0.35f - 0.30f * uy -> "PRECENTRAL"
        uy > 0.65f -> "SUPERIOR"
        uy > 0.25f -> "MIDDLE"
        else -> "INFERIOR"
    }

private fun parietalRegion(
    uy: Float,
    uz: Float,
): String {
    val behindSulcus = 0.15f - 0.30f * uy - uz
    return when {
        behindSulcus < 0.20f -> "POSTCENTRAL"
        uy > 0.60f -> "SUPERIOR"
        behindSulcus < 0.40f -> "SUPRAMARGINAL"
        else -> "ANGULAR"
    }
}

/** [depth] is how far below the lateral fissure the point is. */
private fun temporalRegion(depth: Float): String =
    when {
        depth < 0.35f -> "SUPERIOR"
        depth < 0.70f -> "MIDDLE"
        else -> "INFERIOR"
    }

private fun cerebrumArea(
    lobe: Lobe,
    left: Boolean,
): BrainArea =
    when (lobe) {
        Lobe.Frontal -> if (left) BrainArea.FRONTAL_LEFT else BrainArea.FRONTAL_RIGHT
        Lobe.Parietal -> if (left) BrainArea.PARIETAL_LEFT else BrainArea.PARIETAL_RIGHT
        Lobe.Temporal -> if (left) BrainArea.TEMPORAL_LEFT else BrainArea.TEMPORAL_RIGHT
        Lobe.Occipital -> if (left) BrainArea.OCCIPITAL_LEFT else BrainArea.OCCIPITAL_RIGHT
    }

/** How far a point on the side of the brain is pushed down, so the temporal lobe hangs a little below the rest. */
private fun temporalSag(
    ux: Float,
    uy: Float,
    uz: Float,
): Float = unit((fissureY(uz) - uy) / 0.3f) * unit((0.85f - uz) / 0.25f) * unit((uz + 0.7f) / 0.25f) * ux

private fun MeshBuilder.halfVertex(
    s: HalfShape,
    a: Float,
    b: Float,
) {
    val ux = sin(a) * sin(b)
    val uy = sin(a) * cos(b)
    val uz = cos(a)
    val lump = 1f + s.relief * sin(9f * ux + 4f * uy + 1.3f) * sin(7f * uz + 2f * ux)
    val taper = if (s.cerebrum) 1f - 0.15f * unit(uz) - 0.10f * unit(-uz) else 1f
    val sag = if (s.cerebrum) 0.14f * temporalSag(ux, uy, uz) else 0f
    var height = s.ry * uy * lump
    if (height < 0f) height *= s.flat
    vertex(s.sign * (s.cx + s.rx * ux * lump * taper), s.cy + height - sag, s.cz + s.rz * uz * lump)
}

/**
 * A half-ellipsoid as a grid of [rows] by [cols] facets. [rows] run from the front pole to the back pole; [cols] run
 * from the top of the middle edge, over the outside, to the bottom of the middle edge. [areaOf] names each facet's
 * area from its height and front-to-back position.
 */
private fun MeshBuilder.addHalf(
    s: HalfShape,
    rows: Int,
    cols: Int,
    areaOf: (Float, Float) -> BrainArea,
) {
    val base = vertexCount
    val stride = cols + 1
    val pi = PI.toFloat()
    for (i in 0..rows) {
        for (j in 0..cols) halfVertex(s, pi * i / rows, pi * j / cols)
    }
    for (i in 0 until rows) {
        for (j in 0 until cols) {
            val p = base + i * stride + j
            val uy = sin(pi * (i + 0.5f) / rows) * cos(pi * (j + 0.5f) / cols)
            val uz = cos(pi * (i + 0.5f) / rows)
            val texture =
                when {
                    s.cerebrum -> sin(18f * uy + 9f * uz)
                    i % 2 == 0 -> 1f
                    else -> -1f
                }
            facet(p, p + 1, p + stride + 1, p + stride, areaOf(uy, uz), s.sign * s.cx, s.cy, s.cz, texture)
        }
    }
}

/** The cerebrum half: 0.80 wide, 0.70 tall above the middle, 1.0 either way from front to back, a little lumpy. */
private fun MeshBuilder.addHemisphere(sign: Float) {
    val shape = HalfShape(sign, 0.03f, 0f, 0f, 0.80f, 0.70f, 1f, 0.60f, 0.04f, true)
    addHalf(shape, 28, 14) { uy, uz -> cerebrumArea(lobeAt(uy, uz), sign < 0f) }
}

private fun MeshBuilder.addCerebellum(sign: Float) {
    val shape = HalfShape(sign, 0.02f, -0.40f, -0.60f, 0.44f, 0.20f, 0.36f, 0.70f, 0f, false)
    val area = if (sign < 0f) BrainArea.CEREBELLUM_LEFT else BrainArea.CEREBELLUM_RIGHT
    addHalf(shape, 12, 8) { _, _ -> area }
}

/** The brainstem: a short tapering tube running down and a little back from under the middle of the brain. */
private fun MeshBuilder.addStem() {
    val rings = 6
    val sides = 16
    val base = vertexCount
    val turn = 2f * PI.toFloat()
    for (i in 0..rings) {
        val f = i.toFloat() / rings
        val radius = if (i < rings) 0.14f - 0.04f * f else 0.03f
        for (j in 0 until sides) {
            val t = turn * j / sides
            vertex(radius * cos(t), -0.22f - 0.62f * f, -0.08f - 0.12f * f + radius * sin(t))
        }
    }
    for (i in 0 until rings) {
        val f = (i + 0.5f) / rings
        for (j in 0 until sides) {
            val a = base + i * sides + j
            val b = base + i * sides + (j + 1) % sides
            val c = base + (i + 1) * sides + (j + 1) % sides
            val d = base + (i + 1) * sides + j
            facet(a, b, c, d, BrainArea.BRAINSTEM, 0f, -0.22f - 0.62f * f, -0.08f - 0.12f * f, 0f)
        }
    }
}

/** A thin, dark, slightly shorter ellipsoid between the hemispheres, so the groove between them has a floor. */
private fun MeshBuilder.addFiller() {
    val rows = 6
    val cols = 24
    val base = vertexCount
    val pi = PI.toFloat()
    for (i in 0..rows) {
        val t = pi * i / rows
        for (j in 0 until cols) {
            val s = 2f * pi * j / cols
            val h = sin(t) * cos(s)
            vertex(0.06f * cos(t), 0.66f * h * (if (h > 0f) 1f else 0.6f), 0.96f * sin(t) * sin(s))
        }
    }
    for (i in 0 until rows) {
        for (j in 0 until cols) {
            val a = base + i * cols + j
            val b = base + i * cols + (j + 1) % cols
            val c = base + (i + 1) * cols + (j + 1) % cols
            val d = base + (i + 1) * cols + j
            facet(a, b, c, d, null, 0f, 0f, 0f, 0f)
        }
    }
}

private fun buildBrainMesh(): BrainMesh {
    val builder = MeshBuilder()
    builder.addHemisphere(-1f)
    builder.addHemisphere(1f)
    builder.addCerebellum(-1f)
    builder.addCerebellum(1f)
    builder.addStem()
    builder.addFiller()
    return builder.build()
}

/** The model is built once, the first time the picker is shown. */
internal val brainMesh: BrainMesh by lazy { buildBrainMesh() }

/** Surface colours of the pieces, muted so the chosen areas stand out. Earlier broad choices are not drawn. */
private fun surfaceColour(area: BrainArea): Color =
    when (area) {
        BrainArea.FRONTAL_LEFT, BrainArea.FRONTAL_RIGHT -> Color(0xFF6F93C9)
        BrainArea.PARIETAL_LEFT, BrainArea.PARIETAL_RIGHT -> Color(0xFF7FB26E)
        BrainArea.TEMPORAL_LEFT, BrainArea.TEMPORAL_RIGHT -> Color(0xFFD9A24E)
        BrainArea.OCCIPITAL_LEFT, BrainArea.OCCIPITAL_RIGHT -> Color(0xFFB47FBF)
        BrainArea.CEREBELLUM_LEFT, BrainArea.CEREBELLUM_RIGHT -> Color(0xFF7FAFB5)
        BrainArea.BRAINSTEM -> Color(0xFFA89A8C)
        else -> Color(0xFF8A8A92)
    }

/** What the model looks like right now: which areas are chosen, which one has the writer's attention, and colours. */
internal class BrainLook(
    val selected: Set<BrainArea>,
    val focus: BrainArea?,
    val background: Color,
    val accent: Color,
    val filler: Color,
    /** One neutral colour, with no chosen or focus highlight; taps still resolve to areas. */
    val plain: Boolean = false,
) {
    /** The flat colour of each area, indexed by ordinal. */
    fun palette(): Array<Color> =
        Array(areaCount) { i ->
            if (plain) return@Array surfaceColour(BrainArea.DEEP)
            val area = BrainArea.entries[i]
            val base = if (area in selected) accent else surfaceColour(area)
            if (area == focus) lerp(base, Color.White, 0.2f) else base
        }
}

private const val PERSPECTIVE = 0.12f
private const val VIEW_EXTENT = 1.25f
private const val AMBIENT = 0.45f
private const val SHADE_RANGE = 1f - AMBIENT
private const val RELIEF = 0.05f
private const val DIM = 0.6f
private const val DEPTH_BIAS = 4f
private const val DEPTH_STEPS = 10_000f
private const val FACET_BITS = 24
private const val FACET_MASK = 0xFFFFFFL

// Light comes from the upper left, in front of the camera: (-0.35, 0.45, -0.82), scaled to length 1.
private const val LIGHT_X = -0.3504f
private const val LIGHT_Y = 0.4506f
private const val LIGHT_Z = -0.8211f

private val seam = Stroke(width = 1.2f)

/**
 * Turns the model, flattens it to the screen and paints it back to front. It keeps what it last drew, so [hit] and
 * [anchor] answer for exactly what is on screen. Not thread safe: use it from the UI thread only.
 */
internal class BrainRenderer(
    private val mesh: BrainMesh,
) {
    private val viewZ = FloatArray(mesh.x.size)
    private val screenX = FloatArray(mesh.x.size)
    private val screenY = FloatArray(mesh.x.size)
    private val turned = FloatArray(mesh.facets * 3)
    private val facing = BooleanArray(mesh.facets)
    private val keys = LongArray(mesh.facets)
    private val order = IntArray(mesh.facets)
    private val path = Path()
    private var drawn = 0

    private var cosYaw = 1f
    private var sinYaw = 0f
    private var cosPitch = 1f
    private var sinPitch = 0f
    private var scale = 1f
    private var originX = 0f
    private var originY = 0f

    /** Pixels per model unit at the middle of the model, as last drawn. */
    val unitPixels: Float get() = scale

    fun render(
        scope: DrawScope,
        look: BrainLook,
        view: BrainView,
        zoom: Float,
    ) {
        place(scope.size.width, scope.size.height, view, zoom)
        sortFacets()
        val palette = look.palette()
        val focusIndex = look.focus?.takeUnless { look.plain }?.ordinal ?: NO_AREA
        for (k in 0 until drawn) {
            val f = order[k]
            val idx = mesh.areaIndex[f]
            val base = if (idx == NO_AREA) look.filler else palette[idx]
            val shaded = shade(base, f)
            val dim = focusIndex != NO_AREA && idx != focusIndex
            val colour = if (dim) lerp(shaded, look.background, DIM) else shaded
            outline(f)
            scope.drawPath(path, colour)
            scope.drawPath(path, colour, style = seam)
        }
    }

    /**
     * The area under [point] on screen, or null if the point is empty or on the groove between the hemispheres.
     * With [fine], a lobe is narrowed to the region within it.
     */
    fun hit(
        point: Offset,
        fine: Boolean = false,
    ): BrainArea? {
        for (k in drawn - 1 downTo 0) {
            val f = order[k]
            if (covers(f, point.x, point.y)) {
                val idx = mesh.areaIndex[f]
                return when {
                    idx == NO_AREA -> null
                    fine -> regionAt(BrainArea.entries[idx], mesh.centre[f * 3 + 1], mesh.centre[f * 3 + 2])
                    else -> BrainArea.entries[idx]
                }
            }
        }
        return null
    }

    /** Where [area]'s label sits on screen, or null while that part of the model faces away from the camera. */
    fun anchor(area: BrainArea): Offset? {
        val f = mesh.anchor[area.ordinal]
        if (f < 0 || !facing[f]) return null
        var x = 0f
        var y = 0f
        for (i in 0 until 4) {
            x += screenX[mesh.corners[f * 4 + i]]
            y += screenY[mesh.corners[f * 4 + i]]
        }
        return Offset(x / 4f, y / 4f)
    }

    /** Whether a surface pointing along ([nx], [ny], [nz]) faces the camera by more than [margin], as last drawn. */
    fun faces(
        nx: Float,
        ny: Float,
        nz: Float,
        margin: Float,
    ): Boolean {
        val z1 = -sinYaw * nx + cosYaw * nz
        return -sinPitch * ny + cosPitch * z1 < -margin
    }

    /** Where the model-space point ([x], [y], [z]) lands on screen with the view as last drawn. */
    fun screenOf(
        x: Float,
        y: Float,
        z: Float,
    ): Offset {
        val z1 = -sinYaw * x + cosYaw * z
        val across = cosYaw * x + sinYaw * z
        val up = cosPitch * y + sinPitch * z1
        val depth = -sinPitch * y + cosPitch * z1
        val k = scale / (1f + PERSPECTIVE * depth)
        return Offset(originX + across * k, originY - up * k)
    }

    private fun place(
        width: Float,
        height: Float,
        view: BrainView,
        zoom: Float,
    ) {
        cosYaw = cos(view.yaw)
        sinYaw = sin(view.yaw)
        cosPitch = cos(view.pitch)
        sinPitch = sin(view.pitch)
        scale = minOf(width, height) / 2f / VIEW_EXTENT * zoom
        originX = width / 2f
        originY = height / 2f
        for (v in mesh.x.indices) {
            val p = screenOf(mesh.x[v], mesh.y[v], mesh.z[v])
            screenX[v] = p.x
            screenY[v] = p.y
            viewZ[v] = depthOf(mesh.x[v], mesh.y[v], mesh.z[v])
        }
    }

    private fun depthOf(
        x: Float,
        y: Float,
        z: Float,
    ): Float = -sinPitch * y + cosPitch * (-sinYaw * x + cosYaw * z)

    private fun depthOfFacet(f: Int): Float {
        var sum = 0f
        for (i in 0 until 4) sum += viewZ[mesh.corners[f * 4 + i]]
        return sum / 4f
    }

    /** Turns every facet's normal, drops those facing away, and puts the rest in back-to-front order. */
    private fun sortFacets() {
        var count = 0
        for (f in 0 until mesh.facets) {
            val nx = mesh.normal[f * 3]
            val ny = mesh.normal[f * 3 + 1]
            val nz = mesh.normal[f * 3 + 2]
            val z1 = -sinYaw * nx + cosYaw * nz
            turned[f * 3] = cosYaw * nx + sinYaw * nz
            turned[f * 3 + 1] = cosPitch * ny + sinPitch * z1
            turned[f * 3 + 2] = -sinPitch * ny + cosPitch * z1
            facing[f] = turned[f * 3 + 2] < 0f
            if (facing[f]) {
                val far = (DEPTH_BIAS - depthOfFacet(f)) * DEPTH_STEPS
                keys[count] = (far.toLong() shl FACET_BITS) or f.toLong()
                count++
            }
        }
        keys.sort(0, count)
        for (k in 0 until count) order[k] = (keys[k] and FACET_MASK).toInt()
        drawn = count
    }

    private fun shade(
        base: Color,
        f: Int,
    ): Color {
        val lit = turned[f * 3] * LIGHT_X + turned[f * 3 + 1] * LIGHT_Y + turned[f * 3 + 2] * LIGHT_Z
        val level = (AMBIENT + SHADE_RANGE * max(0f, lit)) * (1f + RELIEF * mesh.texture[f])
        return Color(
            red = (base.red * level).coerceIn(0f, 1f),
            green = (base.green * level).coerceIn(0f, 1f),
            blue = (base.blue * level).coerceIn(0f, 1f),
        )
    }

    private fun outline(f: Int) {
        path.reset()
        path.moveTo(screenX[mesh.corners[f * 4]], screenY[mesh.corners[f * 4]])
        for (i in 1 until 4) path.lineTo(screenX[mesh.corners[f * 4 + i]], screenY[mesh.corners[f * 4 + i]])
        path.close()
    }

    /** Even-odd test: is the screen point ([px], [py]) inside facet [f]? */
    private fun covers(
        f: Int,
        px: Float,
        py: Float,
    ): Boolean {
        var inside = false
        var prev = 3
        for (i in 0 until 4) {
            val a = mesh.corners[f * 4 + i]
            val b = mesh.corners[f * 4 + prev]
            if ((screenY[a] > py) != (screenY[b] > py)) {
                val edgeX = screenX[a] + (screenX[b] - screenX[a]) * (py - screenY[a]) / (screenY[b] - screenY[a])
                if (px < edgeX) inside = !inside
            }
            prev = i
        }
        return inside
    }
}
