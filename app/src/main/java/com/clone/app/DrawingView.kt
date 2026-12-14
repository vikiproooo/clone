package com.clone.app

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLSurfaceView
import android.util.AttributeSet
import android.view.MotionEvent
import com.clone.app.model.AnimationProject
import com.clone.app.state.EditorController

class DrawingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : GLSurfaceView(context, attrs) {
    private val renderer = CanvasRenderer(context)
    private var controller: EditorController? = null

    init {
        setEGLContextClientVersion(2)
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    fun setController(controller: EditorController) {
        this.controller = controller
        renderer.setProject(controller.getProject())
        requestRender()
    }

    fun getController(): EditorController? = controller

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

    // Move tool
    fun selectElementAt(x: Float, y: Float): Boolean {
        return renderer.selectElementAt(x, y)
    }

    fun moveSelected(dx: Float, dy: Float) {
        renderer.moveSelected(dx, dy)
        requestRender()
    }

    fun clearSelection() {
        renderer.clearSelection()
    }

    fun renderFrame(frameIndex: Int): Bitmap {
        return renderer.renderFrame(frameIndex)
    }

    private var strokeActive = false
    private var moveLastX = 0f
    private var moveLastY = 0f
    private var moveActive = false

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val project = renderer.getProject()
        val canvasWidth = project.width.toFloat()
        val canvasHeight = project.height.toFloat()
        val scale = Math.min(width.toFloat() / canvasWidth, height.toFloat() / canvasHeight)
        val dx = (width - canvasWidth * scale) / 2f
        val dy = (height - canvasHeight * scale) / 2f

        fun toCanvas(x: Float, y: Float): FloatArray {
            return floatArrayOf((x - dx) / scale, (y - dy) / scale)
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (renderer.getProject().width > 0 && renderer.getTool() == 7) {
                    // Move tool: try to select element
                    val pts = toCanvas(event.x, event.y)
                    moveLastX = pts[0]
                    moveLastY = pts[1]
                    if (renderer.selectElementAt(pts[0], pts[1])) {
                        moveActive = true
                        return true
                    }
                }
                strokeActive = true
                val pts = toCanvas(event.x, event.y)
                queueEvent { renderer.beginStroke(pts[0], pts[1], event.pressure) }
                requestRender()
            }

            MotionEvent.ACTION_MOVE -> {
                if (moveActive && renderer.getTool() == 7) {
                    val pts = toCanvas(event.x, event.y)
                    val deltaX = pts[0] - moveLastX
                    val deltaY = pts[1] - moveLastY
                    moveLastX = pts[0]
                    moveLastY = pts[1]
                    renderer.moveSelected(deltaX, deltaY)
                    requestRender()
                    return true
                }
                if (!strokeActive) return true
                val pts = toCanvas(event.x, event.y)
                for (i in 0 until event.historySize) {
                    val hPts = toCanvas(event.getHistoricalX(i), event.getHistoricalY(i))
                    queueEvent { renderer.addPoint(hPts[0], hPts[1], event.getHistoricalPressure(i)) }
                }
                queueEvent { renderer.addPoint(pts[0], pts[1], event.pressure) }
                requestRender()
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (moveActive && renderer.getTool() == 7) {
                    moveActive = false
                    renderer.clearSelection()
                    return true
                }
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
