package com.clone.app

import android.content.Context
import android.opengl.GLSurfaceView
import android.util.AttributeSet
import android.view.MotionEvent

/**
 * OpenGL ES drawing surface. Touch input is forwarded to the GL thread through
 * [queueEvent] so the renderer never reads data being mutated by the UI thread.
 */
class DrawingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : GLSurfaceView(context, attrs) {
    private val renderer = CanvasRenderer()

    init {
        setEGLContextClientVersion(2)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    private var strokeActive = false

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                strokeActive = true
                queueEvent { renderer.beginStroke(x, y) }
            }

            MotionEvent.ACTION_MOVE -> {
                if (!strokeActive) return true
                for (i in 0 until event.historySize) {
                    val hx = event.getHistoricalX(i)
                    val hy = event.getHistoricalY(i)
                    queueEvent { renderer.addPoint(hx, hy) }
                }
                queueEvent { renderer.addPoint(x, y) }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (strokeActive) {
                    strokeActive = false
                    queueEvent { renderer.endStroke() }
                }
            }
        }
        return true
    }

    fun setTool(index: Int) {
        queueEvent { renderer.setTool(index) }
    }

    fun undo() {
        queueEvent { renderer.undo() }
    }

    fun redo() {
        queueEvent { renderer.redo() }
    }

    fun togglePlayback() {
        queueEvent { renderer.togglePlayback() }
    }

    fun addFrame() {
        queueEvent { renderer.addFrame() }
    }
}
