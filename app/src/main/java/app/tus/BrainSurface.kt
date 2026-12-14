package app.tus

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private const val VERTEX_SHADER = """
attribute vec3 aPosition;
attribute vec3 aNormal;
attribute float aRegion;
uniform vec4 uTurn;
uniform vec2 uScale;
uniform float uPerspective;
uniform vec3 uLight;
uniform float uAmbient;
varying float vShade;
varying float vRegion;
vec3 turn(vec3 p) {
    float z1 = -uTurn.y * p.x + uTurn.x * p.z;
    return vec3(uTurn.x * p.x + uTurn.y * p.z,
        uTurn.z * p.y + uTurn.w * z1,
        -uTurn.w * p.y + uTurn.z * z1);
}
void main() {
    vec3 p = turn(aPosition);
    float w = 1.0 + uPerspective * p.z;
    gl_Position = vec4(p.xy * uScale, p.z * 0.5 * w, w);
    vShade = uAmbient + (1.0 - uAmbient) * max(dot(turn(aNormal), uLight), 0.0);
    vRegion = aRegion;
}
"""

private const val FRAGMENT_SHADER = """
precision mediump float;
uniform vec3 uColour;
uniform vec3 uGroove;
uniform float uPick;
varying float vShade;
varying float vRegion;
void main() {
    vec3 base = vRegion < 0.5 ? uGroove : uColour;
    vec3 shown = base * vShade;
    gl_FragColor = uPick > 0.5 ? vec4(vRegion / 255.0, 0.0, 0.0, 1.0) : vec4(shown, 1.0);
}
"""

private const val GLES_VERSION = 2
private const val CHANNEL_BITS = 8
private const val DEPTH_BITS = 16
private const val AXES = 3
private const val Y_AXIS = 1
private const val Z_AXIS = 2
private const val CORNERS = 4
private const val FLOATS_PER_VERTEX = 7
private const val BYTE_MASK = 0xFF
private const val LAST_CORNER = CORNERS - 1
private val triangles = intArrayOf(0, 1, 2, 0, 2, LAST_CORNER)

/** Position, normal and region (BrainArea ordinal + 1, or 0 for the groove) for every triangle corner. */
private fun vertexData(mesh: BrainMesh): FloatArray {
    val data = FloatArray(mesh.facets * triangles.size * FLOATS_PER_VERTEX)
    var at = 0
    for (f in 0 until mesh.facets) {
        val index = mesh.areaIndex[f]
        val region =
            if (index < 0) {
                0
            } else {
                val lobe = BrainArea.entries[index]
                regionAt(lobe, mesh.centre[f * AXES + Y_AXIS], mesh.centre[f * AXES + Z_AXIS]).ordinal + 1
            }
        for (corner in triangles) {
            val v = mesh.corners[f * CORNERS + corner]
            data[at++] = mesh.x[v]
            data[at++] = mesh.y[v]
            data[at++] = mesh.z[v]
            for (axis in 0 until AXES) data[at++] = mesh.normal[f * AXES + axis]
            data[at++] = region.toFloat()
        }
    }
    return data
}

private class SurfaceState(
    val view: BrainView,
    val zoom: Float,
    val colour: Color,
    val groove: Color,
    val background: Color,
)

/** Draws from a buffer held on the GPU, and only when asked. A tap is read back from an off-screen region pass. */
private class BrainGlRenderer(
    private val mesh: BrainMesh,
    private val onHit: (BrainArea) -> Unit,
) : GLSurfaceView.Renderer {
    @Volatile var state: SurfaceState? = null

    @Volatile var tap: Offset? = null

    private var program = 0
    private var width = 1
    private var height = 1
    private var count = 0

    override fun onSurfaceCreated(
        gl: GL10?,
        config: EGLConfig?,
    ) {
        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, shader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER))
        GLES20.glAttachShader(program, shader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER))
        GLES20.glLinkProgram(program)
        GLES20.glUseProgram(program)
        upload()
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_DITHER)
    }

    override fun onSurfaceChanged(
        gl: GL10?,
        width: Int,
        height: Int,
    ) {
        this.width = width
        this.height = height
        GLES20.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = state ?: return
        aim(now)
        tap?.let {
            tap = null
            pick(it)
        }
        draw(now.background, false)
    }

    private fun shader(
        type: Int,
        source: String,
    ): Int {
        val id = GLES20.glCreateShader(type)
        GLES20.glShaderSource(id, source)
        GLES20.glCompileShader(id)
        return id
    }

    private fun upload() {
        val data = vertexData(mesh)
        count = data.size / FLOATS_PER_VERTEX
        val bytes = data.size * Float.SIZE_BYTES
        val buffer = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder()).asFloatBuffer()
        buffer.put(data).position(0)
        val ids = IntArray(1)
        GLES20.glGenBuffers(1, ids, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ids[0])
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, bytes, buffer, GLES20.GL_STATIC_DRAW)
        var offset = 0
        for ((name, size) in listOf("aPosition" to AXES, "aNormal" to AXES, "aRegion" to 1)) {
            val at = GLES20.glGetAttribLocation(program, name)
            val stride = FLOATS_PER_VERTEX * Float.SIZE_BYTES
            GLES20.glEnableVertexAttribArray(at)
            GLES20.glVertexAttribPointer(at, size, GLES20.GL_FLOAT, false, stride, offset)
            offset += size * Float.SIZE_BYTES
        }
    }

    private fun uniform(name: String) = GLES20.glGetUniformLocation(program, name)

    private fun aim(now: SurfaceState) {
        val view = now.view
        GLES20.glUniform4f(uniform("uTurn"), cos(view.yaw), sin(view.yaw), cos(view.pitch), sin(view.pitch))
        val scale = min(width, height) / 2f / VIEW_EXTENT * now.zoom
        GLES20.glUniform2f(uniform("uScale"), scale * 2f / width, scale * 2f / height)
        GLES20.glUniform1f(uniform("uPerspective"), PERSPECTIVE)
        GLES20.glUniform3f(uniform("uLight"), LIGHT_X, LIGHT_Y, LIGHT_Z)
        GLES20.glUniform1f(uniform("uAmbient"), AMBIENT)
        GLES20.glUniform3f(uniform("uColour"), now.colour.red, now.colour.green, now.colour.blue)
        GLES20.glUniform3f(uniform("uGroove"), now.groove.red, now.groove.green, now.groove.blue)
    }

    private fun draw(
        background: Color,
        picking: Boolean,
    ) {
        GLES20.glClearColor(background.red, background.green, background.blue, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUniform1f(uniform("uPick"), if (picking) 1f else 0f)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, count)
    }

    private fun pick(point: Offset) {
        draw(Color.Black, true)
        val pixel = ByteBuffer.allocateDirect(Int.SIZE_BYTES)
        val x = point.x.toInt()
        val y = height - 1 - point.y.toInt()
        GLES20.glReadPixels(x, y, 1, 1, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixel)
        val region = pixel.get(0).toInt() and BYTE_MASK
        if (region > 0) onHit(BrainArea.entries[region - 1])
    }
}

private class BrainSurface(
    context: Context,
    mesh: BrainMesh,
    onHit: (BrainArea) -> Unit,
) : GLSurfaceView(context) {
    val brain = BrainGlRenderer(mesh) { area -> post { onHit(area) } }

    init {
        setEGLContextClientVersion(GLES_VERSION)
        setEGLConfigChooser(CHANNEL_BITS, CHANNEL_BITS, CHANNEL_BITS, CHANNEL_BITS, DEPTH_BITS, 0)
        setRenderer(brain)
        renderMode = RENDERMODE_WHEN_DIRTY
    }
}

/** The single-colour brain on the GPU. [view] and [zoom] are read on update, so turning it does not recompose. */
@Composable
internal fun GpuBrain(
    mesh: BrainMesh,
    view: () -> BrainView,
    zoom: () -> Float,
    background: Color,
    onPick: (BrainArea) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val surface = remember(mesh) { BrainSurface(context, mesh, onPick) }
    AndroidView(
        factory = { surface },
        modifier =
            modifier.pointerInput(surface) {
                detectTapGestures { tap ->
                    surface.brain.tap = tap
                    surface.requestRender()
                }
            },
        update = {
            val grey = Color(PLAIN_COLOUR)
            it.brain.state = SurfaceState(view(), zoom(), grey, Color(GROOVE_COLOUR), background)
            it.requestRender()
        },
    )
}
