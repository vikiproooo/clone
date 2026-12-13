package com.clone.app

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.sqrt

/**
 * OpenGL ES 2.0 renderer for the drawing canvas.
 *
 * Strokes are kept as polylines and expanded into triangle strips every frame.
 * All mutating methods are expected to run on the GL thread (see
 * [DrawingView.queueEvent]).
 */
class CanvasRenderer : GLSurfaceView.Renderer {
    private class StrokeData(
        val points: MutableList<FloatArray>,
        val color: FloatArray,
        val width: Float,
        val frame: Int,
    )

    private val strokes = mutableListOf<StrokeData>()
    private val redoStack = mutableListOf<StrokeData>()
    private var current: StrokeData? = null

    private var tool = 0
    private var strokeColor = floatArrayOf(0.1f, 0.1f, 0.12f, 1f)
    private var strokeWidth = 10f

    private var program = 0
    private var aPosition = 0
    private var uResolution = 0
    private var uColor = 0
    private var viewWidth = 1
    private var viewHeight = 1

    private var frameCount = 1
    private var frameIndex = 0

    // ------------------------------------------------------------------
    // Input API (called from the GL thread)
    // ------------------------------------------------------------------

    fun setTool(index: Int) {
        tool = index
    }

    fun setColor(red: Float, green: Float, blue: Float, alpha: Float) {
        strokeColor = floatArrayOf(red, green, blue, alpha)
    }

    fun setWidth(width: Float) {
        strokeWidth = width
    }

    fun beginStroke(x: Float, y: Float) {
        current = StrokeData(
            points = mutableListOf(floatArrayOf(x, y)),
            color = if (tool == 1) floatArrayOf(1f, 1f, 1f, 1f) else strokeColor,
            width = strokeWidth,
            frame = frameIndex,
        )
    }

    fun addPoint(x: Float, y: Float) {
        current?.points?.add(floatArrayOf(x, y))
    }

    fun endStroke() {
        current?.let {
            strokes.add(it)
            redoStack.clear()
        }
        current = null
    }

    fun undo() {
        val index = strokes.indexOfLast { it.frame == frameIndex }
        if (index >= 0) {
            redoStack.add(strokes.removeAt(index))
        }
    }

    fun redo() {
        val index = redoStack.indexOfLast { it.frame == frameIndex }
        if (index >= 0) {
            strokes.add(redoStack.removeAt(index))
        }
    }

    fun addFrame() {
        frameCount++
        frameIndex = frameCount - 1
    }

    fun togglePlayback() {
        if (frameCount > 1) {
            frameIndex = (frameIndex + 1) % frameCount
        }
    }

    // ------------------------------------------------------------------
    // GLSurfaceView.Renderer
    // ------------------------------------------------------------------

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(1f, 1f, 1f, 1f)
        program = buildProgram()
        aPosition = GLES20.glGetAttribLocation(program, "aPosition")
        uResolution = GLES20.glGetUniformLocation(program, "uResolution")
        uColor = GLES20.glGetUniformLocation(program, "uColor")
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewWidth = width
        viewHeight = height
        GLES20.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(program)
        GLES20.glUniform2f(uResolution, viewWidth.toFloat(), viewHeight.toFloat())

        for (stroke in strokes) {
            if (stroke.frame == frameIndex) {
                drawStroke(stroke)
            }
        }
        current?.let { drawStroke(it) }
    }

    private fun drawStroke(stroke: StrokeData) {
        val points = stroke.points
        if (points.isEmpty()) return

        val half = stroke.width / 2f
        val vertices = ArrayList<Float>(points.size * 4)

        if (points.size == 1) {
            val point = points[0]
            vertices.add(point[0] - half)
            vertices.add(point[1] - half)
            vertices.add(point[0] + half)
            vertices.add(point[1] - half)
            vertices.add(point[0] - half)
            vertices.add(point[1] + half)
            vertices.add(point[0] + half)
            vertices.add(point[1] + half)
        } else {
            for (i in points.indices) {
                val previous = points[if (i == 0) 0 else i - 1]
                val next = points[if (i == points.size - 1) i else i + 1]
                var dx = next[0] - previous[0]
                var dy = next[1] - previous[1]
                val length = sqrt(dx * dx + dy * dy)
                if (length < 0.0001f) {
                    dx = 0f
                    dy = 1f
                } else {
                    dx /= length
                    dy /= length
                }
                val nx = -dy * half
                val ny = dx * half
                vertices.add(points[i][0] + nx)
                vertices.add(points[i][1] + ny)
                vertices.add(points[i][0] - nx)
                vertices.add(points[i][1] - ny)
            }
        }

        val buffer = makeBuffer(vertices.toFloatArray())
        GLES20.glEnableVertexAttribArray(aPosition)
        GLES20.glVertexAttribPointer(
            aPosition,
            2,
            GLES20.GL_FLOAT,
            false,
            0,
            buffer,
        )
        GLES20.glUniform4fv(uColor, 1, stroke.color, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, vertices.size / 2)
        GLES20.glDisableVertexAttribArray(aPosition)
    }

    private fun makeBuffer(data: FloatArray): FloatBuffer {
        val buffer = ByteBuffer
            .allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        buffer.put(data)
        buffer.position(0)
        return buffer
    }

    private fun buildProgram(): Int {
        val vertexShader = compileShader(
            GLES20.GL_VERTEX_SHADER,
            """
            attribute vec2 aPosition;
            uniform vec2 uResolution;
            void main() {
                vec2 clip = aPosition / uResolution * 2.0 - 1.0;
                gl_Position = vec4(clip.x, -clip.y, 0.0, 1.0);
            }
            """,
        )
        val fragmentShader = compileShader(
            GLES20.GL_FRAGMENT_SHADER,
            """
            precision mediump float;
            uniform vec4 uColor;
            void main() {
                gl_FragColor = uColor;
            }
            """,
        )
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vertexShader)
        GLES20.glAttachShader(program, fragmentShader)
        GLES20.glLinkProgram(program)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            throw RuntimeException("Link failed: ${GLES20.glGetProgramInfoLog(program)}")
        }
        return program
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            throw RuntimeException(
                "Shader compile failed: ${GLES20.glGetShaderInfoLog(shader)}",
            )
        }
        return shader
    }
}
