package com.clone.app.state

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.os.Handler
import android.os.Looper
import com.clone.app.model.*
import java.io.File
import java.util.UUID

/**
 * Editing state for a single animation project.
 *
 * Owns the mutable project, current frame/layer selection, tool settings,
 * playback, and undo/redo history.
 */
class EditorController(private val project: AnimationProject) {
    private var frameIndex = 0
    private var layerIndex = 0

    // Tool state
    private var tool = 0 // 0 brush, 1 eraser, 2 fill, 3 shapes, 4 text, 5 lasso, 6 pick, 7 move
    private var brushColor = Color.argb(255, 27, 27, 31)
    private var brushWidth = 10f
    private var brushOpacity = 1f
    private var pressureEnabled = true
    private var smoothingEnabled = true
    private var mirrorEnabled = false
    private var gridEnabled = false

    // Pending text insertion
    private var pendingTextX = 0f
    private var pendingTextY = 0f
    private var waitingForText = false

    // Onion skin
    private var onionEnabled = false
    private var onionBefore = 1
    private var onionAfter = 1
    private var onionOpacity = 0.35f

    // Playback
    private var playing = false
    private var playHandler = Handler(Looper.getMainLooper())
    private var playRunnable: Runnable? = null

    // Undo/redo
    private val undoStack = mutableListOf<String>()
    private val redoStack = mutableListOf<String>()
    private val maxHistory = 50

    private var listeners = mutableListOf<() -> Unit>()

    // ------------------------------------------------------------------
    // Project
    // ------------------------------------------------------------------

    fun getProject(): AnimationProject = project

    fun getFrameIndex(): Int = frameIndex

    fun getLayerIndex(): Int = layerIndex

    fun getCurrentFrame(): Frame? = project.frames.getOrNull(frameIndex)

    fun getCurrentLayer(): LayerInfo? = project.layers.getOrNull(layerIndex)

    fun getCurrentElements(): List<Element> {
        val layer = getCurrentLayer() ?: return emptyList()
        return getCurrentFrame()?.elementsFor(layer.id)?.toList() ?: emptyList()
    }

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    private fun notifyListeners() {
        for (l in listeners) l()
    }

    private fun markChanged() {
        project.updatedAt = System.currentTimeMillis()
        notifyListeners()
    }

    // ------------------------------------------------------------------
    // Selection
    // ------------------------------------------------------------------

    fun selectFrame(index: Int) {
        frameIndex = index.coerceIn(0, project.frames.size - 1)
        notifyListeners()
    }

    fun selectLayer(index: Int) {
        layerIndex = index.coerceIn(0, project.layers.size - 1)
        notifyListeners()
    }

    // ------------------------------------------------------------------
    // Tool settings
    // ------------------------------------------------------------------

    fun getTool(): Int = tool

    fun setTool(index: Int) {
        tool = index
        notifyListeners()
    }

    fun getColor(): Int = brushColor

    fun setColor(color: Int) {
        brushColor = color
        notifyListeners()
    }

    fun getBrushWidth(): Float = brushWidth

    fun setBrushWidth(width: Float) {
        brushWidth = width.coerceIn(0.5f, 400f)
        notifyListeners()
    }

    fun getBrushOpacity(): Float = brushOpacity

    fun setBrushOpacity(opacity: Float) {
        brushOpacity = opacity.coerceIn(0.01f, 1f)
        notifyListeners()
    }

    fun isPressureEnabled(): Boolean = pressureEnabled

    fun togglePressure() {
        pressureEnabled = !pressureEnabled
        notifyListeners()
    }

    fun isSmoothingEnabled(): Boolean = smoothingEnabled

    fun toggleSmoothing() {
        smoothingEnabled = !smoothingEnabled
        notifyListeners()
    }

    fun isMirrorEnabled(): Boolean = mirrorEnabled

    fun toggleMirror() {
        mirrorEnabled = !mirrorEnabled
        notifyListeners()
    }

    fun isGridEnabled(): Boolean = gridEnabled

    fun toggleGrid() {
        gridEnabled = !gridEnabled
        notifyListeners()
    }

    fun isWaitingForText(): Boolean = waitingForText

    fun setWaitingForText(waiting: Boolean) {
        waitingForText = waiting
    }

    fun setPendingTextPosition(x: Float, y: Float) {
        pendingTextX = x
        pendingTextY = y
    }

    fun getPendingTextX(): Float = pendingTextX

    fun getPendingTextY(): Float = pendingTextY

    fun addText(x: Float, y: Float, text: String, fontSize: Float) {
        val layer = getCurrentLayer() ?: return
        if (layer.locked) return
        pushUndo()
        getCurrentFrame()?.elementsFor(layer.id)?.add(
            com.clone.app.model.TextElement(
                text = text,
                x = x,
                y = y,
                color = brushColor,
                fontSize = fontSize,
            )
        )
        markChanged()
    }

    // ------------------------------------------------------------------
    // Onion skin
    // ------------------------------------------------------------------

    fun isOnionEnabled(): Boolean = onionEnabled

    fun toggleOnionSkin() {
        onionEnabled = !onionEnabled
        notifyListeners()
    }

    fun getOnionBefore(): Int = onionBefore

    fun setOnionBefore(count: Int) {
        onionBefore = count.coerceIn(0, 5)
        notifyListeners()
    }

    fun getOnionAfter(): Int = onionAfter

    fun setOnionAfter(count: Int) {
        onionAfter = count.coerceIn(0, 5)
        notifyListeners()
    }

    fun getOnionOpacity(): Float = onionOpacity

    fun setOnionOpacity(opacity: Float) {
        onionOpacity = opacity.coerceIn(0.05f, 1f)
        notifyListeners()
    }

    // ------------------------------------------------------------------
    // FPS
    // ------------------------------------------------------------------

    fun getFps(): Float = project.fps

    fun setFps(fps: Float) {
        project.fps = fps.coerceIn(1f, 60f)
        markChanged()
    }

    // ------------------------------------------------------------------
    // Background
    // ------------------------------------------------------------------

    fun getBackground(): Int = project.background

    fun setBackground(color: Int) {
        project.background = color
        markChanged()
    }

    // ------------------------------------------------------------------
    // Project name
    // ------------------------------------------------------------------

    fun getProjectName(): String = project.name

    fun setProjectName(name: String) {
        project.name = name.trim().ifEmpty { "Untitled" }
        markChanged()
    }

    // ------------------------------------------------------------------
    // Drawing
    // ------------------------------------------------------------------

    fun addElement(element: Element) {
        val layer = getCurrentLayer() ?: return
        if (layer.locked) return
        pushUndo()
        getCurrentFrame()?.elementsFor(layer.id)?.add(element)
        markChanged()
    }

    fun addElements(elements: List<Element>) {
        if (elements.isEmpty()) return
        val layer = getCurrentLayer() ?: return
        if (layer.locked) return
        pushUndo()
        getCurrentFrame()?.elementsFor(layer.id)?.addAll(elements)
        markChanged()
    }

    fun removeElementAt(index: Int) {
        val layer = getCurrentLayer() ?: return
        if (layer.locked) return
        val elements = getCurrentFrame()?.elementsFor(layer.id) ?: return
        if (index < 0 || index >= elements.size) return
        pushUndo()
        elements.removeAt(index)
        markChanged()
    }

    fun clearLayer() {
        val layer = getCurrentLayer() ?: return
        if (layer.locked) return
        pushUndo()
        getCurrentFrame()?.elementsFor(layer.id)?.clear()
        markChanged()
    }

    fun replaceLayerElements(elements: List<Element>) {
        pushUndo()
        val layer = getCurrentLayer() ?: return
        getCurrentFrame()?.content?.put(layer.id, elements.toMutableList())
        markChanged()
    }

    // ------------------------------------------------------------------
    // Frames
    // ------------------------------------------------------------------

    fun addFrame(duplicate: Boolean = false) {
        pushUndo()
        val source = getCurrentFrame()
        val newFrame = Frame()
        for (layer in project.layers) {
            val elements = if (duplicate) {
                source?.elementsFor(layer.id)?.map { it.copy() }?.toMutableList()
                    ?: mutableListOf<Element>()
            } else {
                mutableListOf<Element>()
            }
            newFrame.content[layer.id] = elements
        }
        project.frames.add(frameIndex + 1, newFrame)
        frameIndex++
        markChanged()
    }

    fun duplicateFrame() {
        addFrame(duplicate = true)
    }

    fun deleteFrame() {
        if (project.frames.size <= 1) return
        pushUndo()
        project.frames.removeAt(frameIndex)
        frameIndex = frameIndex.coerceIn(0, project.frames.size - 1)
        markChanged()
    }

    fun setFrameHold(hold: Int) {
        pushUndo()
        getCurrentFrame()?.hold = hold.coerceIn(1, 120)
        markChanged()
    }

    fun moveFrame(from: Int, to: Int) {
        if (from == to) return
        if (from < 0 || to < 0 || from >= project.frames.size || to >= project.frames.size) return
        pushUndo()
        val frame = project.frames.removeAt(from)
        project.frames.add(to, frame)
        frameIndex = to
        markChanged()
    }

    fun copyFrame() {
        // Clipboard handled by UI layer
    }

    fun pasteFrame() {
        // Clipboard handled by UI layer
    }

    // ------------------------------------------------------------------
    // Layers
    // ------------------------------------------------------------------

    fun addLayer() {
        pushUndo()
        val layer = LayerInfo(name = "Layer ${project.layers.size + 1}")
        project.layers.add(0, layer)
        for (frame in project.frames) {
            frame.content[layer.id] = mutableListOf()
        }
        markChanged()
    }

    fun duplicateLayer() {
        pushUndo()
        val source = getCurrentLayer() ?: return
        val copy = LayerInfo(
            name = "${source.name} copy",
            opacity = source.opacity,
            blendMode = source.blendMode,
        )
        project.layers.add(layerIndex + 1, copy)
        for (frame in project.frames) {
            frame.content[copy.id] =
                frame.elementsFor(source.id).map { it.copy() }.toMutableList()
        }
        markChanged()
    }

    fun deleteLayer() {
        if (project.layers.size <= 1) return
        pushUndo()
        val id = getCurrentLayer()!!.id
        project.layers.removeAt(layerIndex)
        layerIndex = layerIndex.coerceIn(0, project.layers.size - 1)
        for (frame in project.frames) {
            frame.content.remove(id)
        }
        markChanged()
    }

    fun moveLayer(from: Int, to: Int) {
        if (from == to) return
        if (from < 0 || to < 0 || from >= project.layers.size || to >= project.layers.size) return
        pushUndo()
        val layer = project.layers.removeAt(from)
        project.layers.add(to, layer)
        layerIndex = to
        markChanged()
    }

    fun setLayerVisible(index: Int, visible: Boolean) {
        project.layers[index].visible = visible
        markChanged()
    }

    fun setLayerLocked(index: Int, locked: Boolean) {
        project.layers[index].locked = locked
        markChanged()
    }

    fun setLayerOpacity(index: Int, opacity: Float) {
        project.layers[index].opacity = opacity.coerceIn(0f, 1f)
        markChanged()
    }

    fun setLayerBlendMode(index: Int, mode: BlendMode) {
        project.layers[index].blendMode = mode
        markChanged()
    }

    fun renameLayer(index: Int, name: String) {
        val trimmed = name.trim()
        if (trimmed.isNotEmpty()) {
            project.layers[index].name = trimmed
            markChanged()
        }
    }

    // ------------------------------------------------------------------
    // Playback
    // ------------------------------------------------------------------

    fun isPlaying(): Boolean = playing

    fun togglePlayback() {
        if (playing) stopPlayback() else startPlayback()
    }

    fun startPlayback() {
        if (project.frames.size < 2) return
        playing = true
        frameIndex = 0
        playRunnable = object : Runnable {
            override fun run() {
                if (!playing) return
                frameIndex = (frameIndex + 1) % project.frames.size
                notifyListeners()
                playHandler.postDelayed(this, (1000 / project.fps).toLong())
            }
        }
        playHandler.postDelayed(playRunnable!!, (1000 / project.fps).toLong())
    }

    fun stopPlayback() {
        playing = false
        playHandler.removeCallbacks(playRunnable!!)
        playRunnable = null
        notifyListeners()
    }

    // ------------------------------------------------------------------
    // Undo / redo
    // ------------------------------------------------------------------

    fun canUndo(): Boolean = undoStack.isNotEmpty()

    fun canRedo(): Boolean = redoStack.isNotEmpty()

    private fun pushUndo() {
        val json = project.toJson().toString()
        undoStack.add(json)
        if (undoStack.size > maxHistory) undoStack.removeAt(0)
        redoStack.clear()
    }

    fun checkpoint() {
        pushUndo()
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.add(project.toJson().toString())
        val json = undoStack.removeAt(undoStack.size - 1)
        restoreFromJson(json)
        notifyListeners()
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.add(project.toJson().toString())
        val json = redoStack.removeAt(redoStack.size - 1)
        restoreFromJson(json)
        notifyListeners()
    }

    private fun restoreFromJson(json: String) {
        try {
            val restored = AnimationProject.fromJson(org.json.JSONObject(json))
            // Copy mutable state back
            project.name = restored.name
            project.fps = restored.fps
            project.background = restored.background
            project.layers.clear()
            project.layers.addAll(restored.layers)
            project.frames.clear()
            project.frames.addAll(restored.frames)
            project.updatedAt = System.currentTimeMillis()
            frameIndex = frameIndex.coerceIn(0, project.frames.size - 1)
            layerIndex = layerIndex.coerceIn(0, project.layers.size - 1)
        } catch (_: Exception) {
            // Ignore corrupt undo states
        }
    }

    // ------------------------------------------------------------------
    // Dispose
    // ------------------------------------------------------------------

    fun dispose() {
        stopPlayback()
    }
}
