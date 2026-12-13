package com.clone.app

import android.content.Context
import android.opengl.GLSurfaceView
import android.util.AttributeSet
import android.view.MotionEvent
import com.clone.app.model.AnimationProject

class DrawingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : GLSurfaceView(context, attrs) {
    private val renderer = CanvasRenderer(context)

    init {
        setEGLContextClientVersion(2)
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    fun setProject(project: AnimationProject) {
        queueEvent { renderer.setProject(project) }
        requestRender()
    }

    fun getProject(): AnimationProject = renderer.getProject()

    fun getFrameIndex(): Int = renderer.getFrameIndex()

    fun selectFrame(index: Int) {
        queueEvent { renderer.selectFrame(index) }
        requestRender()
    }

    fun setTool(index: Int) {
        queueEvent { renderer.setTool(index) }
    }

    fun setColor(color: Int) {
        queueEvent { renderer.setColor(color) }
    }

    fun setWidth(width: Float) {
        queueEvent { renderer.setWidth(width) }
    }

    fun setOpacity(opacity: Float) {
        queueEvent { renderer.setOpacity(opacity) }
    }

    fun togglePressure() {
        queueEvent { renderer.togglePressure() }
    }

    fun toggleSmoothing() {
        queueEvent { renderer.toggleSmoothing() }
    }

    fun toggleMirror() {
        queueEvent { renderer.toggleMirror() }
    }

    fun toggleGrid() {
        queueEvent { renderer.toggleGrid() }
    }

    fun toggleOnionSkin() {
        queueEvent { renderer.toggleOnionSkin() }
    }

    fun setOnionBefore(count: Int) {
        queueEvent { renderer.setOnionBefore(count) }
    }

    fun setOnionAfter(count: Int) {
        queueEvent { renderer.setOnionAfter(count) }
    }

    fun setOnionOpacity(opacity: Float) {
        queueEvent { renderer.setOnionOpacity(opacity) }
    }

    fun addFrame() {
        queueEvent { renderer.addFrame() }
        requestRender()
    }

    fun duplicateFrame() {
        queueEvent { renderer.duplicateFrame() }
        requestRender()
    }

    fun deleteFrame() {
        queueEvent { renderer.deleteFrame() }
        requestRender()
    }

    fun setFrameHold(hold: Int) {
        queueEvent { renderer.setFrameHold(hold) }
        requestRender()
    }

    fun addLayer() {
        queueEvent { renderer.addLayer() }
        requestRender()
    }

    fun deleteLayer() {
        queueEvent { renderer.deleteLayer() }
        requestRender()
    }

    fun clearLayer() {
        queueEvent { renderer.clearLayer() }
        requestRender()
    }

    fun undo() {
        queueEvent { renderer.undo() }
        requestRender()
    }

    fun redo() {
        queueEvent { renderer.redo() }
        requestRender()
    }

    fun togglePlayback() {
        queueEvent { renderer.togglePlayback() }
        requestRender()
    }

    fun fillAt(x: Float, y: Float) {
        queueEvent { renderer.fillAt(x, y) }
        requestRender()
    }

    fun pickColorAt(x: Float, y: Float) {
        queueEvent { renderer.pickColorAt(x, y) }
        requestRender()
    }

    fun addText(x: Float, y: Float, text: String, fontSize: Float) {
        queueEvent { renderer.addText(x, y, text, fontSize) }
        requestRender()
    }

    fun beginStroke(x: Float, y: Float, pressure: Float) {
        queueEvent { renderer.beginStroke(x, y, pressure) }
        requestRender()
    }

    fun addPoint(x: Float, y: Float, pressure: Float) {
        queueEvent { renderer.addPoint(x, y, pressure) }
        requestRender()
    }

    fun endStroke() {
        queueEvent { renderer.endStroke() }
        requestRender()
    }

    private var strokeActive = false

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val canvasWidth = renderer.getProject().width.toFloat()
        val canvasHeight = renderer.getProject().height.toFloat()
        val scale = Math.min(width.toFloat() / canvasWidth, height.toFloat() / canvasHeight)
        val dx = (width - canvasWidth * scale) / 2f
        val dy = (height - canvasHeight * scale) / 2f

        fun toCanvas(x: Float, y: Float): FloatArray {
            return floatArrayOf((x - dx) / scale, (y - dy) / scale)
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                strokeActive = true
                val (cx, cy) = toCanvas(event.x, event.y).let { it[0] to it[1] }
                queueEvent { renderer.beginStroke(cx, cy, event.pressure) }
                requestRender()
            }

            MotionEvent.ACTION_MOVE -> {
                if (!strokeActive) return true
                val (cx, cy) = toCanvas(event.x, event.y).let { it[0] to it[1] }
                for (i in 0 until event.historySize) {
                    val (hx, hy) = toCanvas(event.getHistoricalX(i), event.getHistoricalY(i)).let { it[0] to it[1] }
                    queueEvent { renderer.addPoint(hx, hy, event.getHistoricalPressure(i)) }
                }
                queueEvent { renderer.addPoint(cx, cy, event.pressure) }
                requestRender()
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (strokeActive) {
                    strokeActive = false
                    queueEvent { renderer.endStroke() }
                    requestRender()
                }
            }
        }
        return true
    }
}
