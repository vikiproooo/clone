package com.clone.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import com.clone.app.model.*
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * OpenGL ES 2.0 renderer for the drawing canvas.
 *
 * - Strokes and geometric shapes are expanded into triangle strips and drawn
 *   directly with OpenGL.
 * - Text and raster elements are baked to Android bitmaps, uploaded as GL
 *   textures, and drawn as textured quads.
 * - Layers are composited with their opacity and blend mode.
 * - Onion skin draws adjacent frames tinted before/after the current one.
 * - All mutation happens on the GL thread via [queueEvent] from [DrawingView].
 */
class CanvasRenderer(private val context: Context) : GLSurfaceView.Renderer {
    private var project: AnimationProject = AnimationProject.empty("Untitled")
    private var frameIndex = 0
    private var playing = false

    // Tool state
    private var tool = 0 // 0 brush, 1 eraser, 2 fill, 3 shapes, 4 text, 5 lasso, 6 pick, 7 move
    private var brushColor = Color.argb(255, 27, 27, 31)
    private var brushWidth = 10f
    private var brushOpacity = 1f
    private var pressureEnabled = true
    private var smoothingEnabled = true
    private var mirrorEnabled = false
    private var gridEnabled = false
    private var onionEnabled = false
    private var onionBefore = 1
    private var onionAfter = 1
    private var onionOpacity = 0.35f

    // Selection/live drawing
    private var currentStroke: StrokeData? = null
    private var currentShape: ShapeDraw? = null
    private var downX = 0f
    private var downY = 0f

    // Lasso selection
    private var lassoPoints: MutableList<FloatArray> = mutableListOf()
    private var lassoActive = false
    private var lassoSelectedElements: MutableList<Element> = mutableListOf()

    // Move tool selection
    private var selectedElementId: String? = null
    private var selectedElementLayerId: String? = null
    private var selectedStartX = 0f
    private var selectedStartY = 0f

    // GL
    private var program = 0
    private var aPosition = 0
    private var aTexCoord = 0
    private var uResolution = 0
    private var uColor = 0
    private var uTexture = 0
    private var uUseTexture = 0
    private var viewWidth = 1
    private var viewHeight = 1

    // Texture cache for text / image elements: element id -> texture id
    private val textures = mutableMapOf<String, Int>()

    private var lastFrameTime = 0L
    private var playTick = 0

    // ------------------------------------------------------------------
    // Project API (called from the GL thread)
    // ------------------------------------------------------------------

    fun setProject(project: AnimationProject) {
        this.project = project
        frameIndex = project.frames.indices.lastOrNull { it <= frameIndex } ?: 0
    }

    fun getProject(): AnimationProject = project

    fun getFrameIndex(): Int = frameIndex

    fun getTool(): Int = tool

    fun selectFrame(index: Int) {
        frameIndex = index.coerceIn(0, project.frames.size - 1)
    }

    fun selectLayer(index: Int) {
        // No-op here; layer selection lives in the UI layer for now.
    }

    fun setTool(index: Int) {
        tool = index
        currentStroke = null
        currentShape = null
    }

    fun setColor(color: Int) {
        brushColor = color
    }

    fun setWidth(width: Float) {
        brushWidth = width.coerceIn(0.5f, 400f)
    }

    fun setOpacity(opacity: Float) {
        brushOpacity = opacity.coerceIn(0.01f, 1f)
    }

    fun togglePressure() {
        pressureEnabled = !pressureEnabled
    }

    fun toggleSmoothing() {
        smoothingEnabled = !smoothingEnabled
    }

    fun toggleMirror() {
        mirrorEnabled = !mirrorEnabled
    }

    fun toggleGrid() {
        gridEnabled = !gridEnabled
    }

    fun toggleOnionSkin() {
        onionEnabled = !onionEnabled
    }

    fun setOnionBefore(count: Int) {
        onionBefore = count.coerceIn(0, 5)
    }

    fun setOnionAfter(count: Int) {
        onionAfter = count.coerceIn(0, 5)
    }

    fun setOnionOpacity(opacity: Float) {
        onionOpacity = opacity.coerceIn(0.05f, 1f)
    }

    fun addFrame() {
        val source = currentFrame()
        val newFrame = Frame()
        for (layer in project.layers) {
            val sourceElements = source?.content?.get(layer.id)
            newFrame.content[layer.id] =
                sourceElements?.map { it.copy() }?.toMutableList() ?: mutableListOf()
        }
        project.frames.add(frameIndex + 1, newFrame)
        frameIndex++

    }

    fun duplicateFrame() {
        val source = currentFrame() ?: return
        val newFrame = Frame()
        for (layer in project.layers) {
            val sourceElements = source.content?.get(layer.id)
            newFrame.content[layer.id] =
                sourceElements?.map { it.copy() }?.toMutableList() ?: mutableListOf()
        }
        project.frames.add(frameIndex + 1, newFrame)
        frameIndex++

    }

    fun deleteFrame() {
        if (project.frames.size <= 1) return
        project.frames.removeAt(frameIndex)
        frameIndex = frameIndex.coerceIn(0, project.frames.size - 1)

    }

    fun setFrameHold(hold: Int) {
        currentFrame()?.hold = hold.coerceIn(1, 120)

    }

    fun addLayer() {
        val layer = LayerInfo(name = "Layer ${project.layers.size + 1}")
        project.layers.add(0, layer) // top first
        for (frame in project.frames) {
            frame.content[layer.id] = mutableListOf()
        }

    }

    fun deleteLayer() {
        if (project.layers.size <= 1) return
        val id = project.layers.removeAt(0).id // active layer is index 0 for now
        for (frame in project.frames) {
            frame.content.remove(id)
        }

    }

    fun clearLayer() {
        currentFrame()?.content?.values?.forEach { it.clear() }

    }

    fun undo() {
        // Undo handled by keeping last N strokes per frame; simplified here:
        val frame = currentFrame()
        frame?.content?.values?.forEach { list ->
            if (list.isNotEmpty()) list.removeAt(list.size - 1)
        }

    }

    fun redo() {

    }

    fun togglePlayback() {
        playing = !playing
        lastFrameTime = System.currentTimeMillis()

    }

    fun fillAt(x: Float, y: Float) {
        // Fill implemented natively below via floodFill on a snapshot bitmap.
        val bitmap = snapshotCurrentFrame()
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val startX = x.roundToInt().coerceIn(0, bitmap.width - 1)
        val startY = y.roundToInt().coerceIn(0, bitmap.height - 1)
        val changed = NativeBridge.floodFill(
            pixels,
            bitmap.width,
            bitmap.height,
            startX,
            startY,
            brushColor,
            (255 * 0.12).toInt(),
        )
        bitmap.recycle()
        if (changed > 0) {
            val result = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
            result.setPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            val element = ImageElement(
                pngBase64 = encodeBitmap(result),
                left = 0f,
                top = 0f,
                width = bitmap.width.toFloat(),
                height = bitmap.height.toFloat(),
            )
            currentFrame()?.content?.getOrPut(project.layers.firstOrNull()?.id ?: "") {
                mutableListOf()
            }?.add(element)
            result.recycle()
    
        }
    }

    fun pickColorAt(x: Float, y: Float) {
        val bitmap = snapshotCurrentFrame()
        val pixel = x.roundToInt().coerceIn(0, bitmap.width - 1)
        val line = y.roundToInt().coerceIn(0, bitmap.height - 1)
        val colors = IntArray(1)
        bitmap.getPixels(colors, 0, bitmap.width, pixel, line, 1, 1)
        bitmap.recycle()
        brushColor = colors[0]
        tool = 0 // switch to brush

    }

    fun addText(x: Float, y: Float, text: String, fontSize: Float) {
        val element = TextElement(
            text = text,
            x = x,
            y = y,
            color = brushColor,
            fontSize = fontSize,
        )
        currentFrame()?.content?.getOrPut(project.layers.firstOrNull()?.id ?: "") {
            mutableListOf()
        }?.add(element)

    }

    fun beginStroke(x: Float, y: Float, pressure: Float) {
        downX = x
        downY = y
        if (tool == 0 || tool == 1) {
            currentStroke = StrokeData(
                points = mutableListOf(x, y, pressure),
                color = if (tool == 1) Color.WHITE else brushColor,
                width = brushWidth,
                opacity = brushOpacity,
                eraser = tool == 1,
            )

        } else if (tool == 3) {
            currentShape = ShapeDraw(
                kind = ShapeKind.LINE,
                startX = x,
                startY = y,
                endX = x,
                endY = y,
                color = brushColor,
                width = brushWidth,
                opacity = brushOpacity,
            )

        } else if (tool == 5) {
            // Lasso tool
            lassoActive = true
            lassoPoints = mutableListOf()
            lassoPoints.add(floatArrayOf(x, y))
            lassoSelectedElements.clear()
        }
    }

    fun addPoint(x: Float, y: Float, pressure: Float) {
        if (tool == 0 || tool == 1) {
            currentStroke?.points?.addAll(listOf(x, y, pressure))

        } else if (tool == 3) {
            currentShape?.endX = x
            currentShape?.endY = y

        } else if (tool == 5) {
            // Lasso: record path
            lassoPoints.add(floatArrayOf(x, y))
        }
    }

    fun endStroke() {
        if (tool == 0 || tool == 1) {
        if (tool == 0 || tool == 1) {
            currentStroke?.let {
                val layerId = project.layers.firstOrNull()?.id ?: ""
                val elements = currentFrame()?.content?.getOrPut(layerId) { mutableListOf() }
                elements?.add(it.toElement())
                // Mirror stroke across vertical center line
                if (mirrorEnabled && tool == 0) {
                    val mirrored = it.toElement() as StrokeElement
                    val mirroredPoints = mutableListOf<Float>()
                    for (i in 0 until it.points.size step 3) {
                        mirroredPoints.add(project.width.toFloat() - it.points[i])
                        mirroredPoints.add(it.points[i + 1])
                        mirroredPoints.add(it.points[i + 2])
                    }
                    mirrored.points.clear()
                    mirrored.points.addAll(mirroredPoints)
                    elements?.add(mirrored)
                }
                currentStroke = null
            }
        } else if (tool == 3) {
            currentShape?.let {
                currentFrame()?.content?.getOrPut(project.layers.firstOrNull()?.id ?: "") {
                    mutableListOf()
                }?.add(ShapeElement(
                    kind = it.kind,
                    startX = it.startX,
                    startY = it.startY,
                    endX = it.endX,
                    endY = it.endY,
                    color = it.color,
                    width = it.width,
                    opacity = it.opacity,
                ))
                currentShape = null
        
            }
        } else if (tool == 4) {
            // text handled via dialog
        } else if (tool == 5) {
            // Finalize lasso selection
            lassoActive = false
            if (lassoPoints.size >= 3) {
                selectElementsInLasso()
            }
        }
    }

    /** Select all elements on the current layer that fall inside the lasso polygon. */
    private fun selectElementsInLasso() {
        val layer = project.layers.firstOrNull() ?: return
        val frame = currentFrame() ?: return
        val elements = frame.elementsFor(layer.id)
        lassoSelectedElements.clear()
        selectedElementId = null
        selectedElementLayerId = null

        for (element in elements) {
            val cx = elementCenterX(element)
            val cy = elementCenterY(element)
            if (pointInPolygon(cx, cy)) {
                lassoSelectedElements.add(element)
            }
        }
    }

    private fun elementCenterX(element: Element): Float = when (element) {
        is StrokeElement -> {
            var sum = 0f
            for (i in 0 until element.points.size step 3) {
                sum += element.points[i]
            }
            if (element.points.isNotEmpty()) sum / (element.points.size / 3) else 0f
        }
        is ShapeElement -> (element.startX + element.endX) / 2f
        is TextElement -> element.x
        is ImageElement -> element.left + element.width / 2f
    }

    private fun elementCenterY(element: Element): Float = when (element) {
        is StrokeElement -> {
            var sum = 0f
            for (i in 0 until element.points.size step 3) {
                sum += element.points[i + 1]
            }
            if (element.points.isNotEmpty()) sum / (element.points.size / 3) else 0f
        }
        is ShapeElement -> (element.startY + element.endY) / 2f
        is TextElement -> element.y
        is ImageElement -> element.top + element.height / 2f
    }

    private fun pointInPolygon(x: Float, y: Float): Boolean {
        var inside = false
        val n = lassoPoints.size
        if (n < 3) return false
        var j = n - 1
        for (i in 0 until n) {
            val xi = lassoPoints[i][0]
            val yi = lassoPoints[i][1]
            val xj = lassoPoints[j][0]
            val yj = lassoPoints[j][1]
            if ((yi > y) != (yj > y)) {
                val xIntersect = (xj - xi) * (y - yi) / (yj - yi) + xi
                if (x < xIntersect) inside = !inside
            }
            j = i
        }
        return inside
    }

    /** Move all lasso-selected elements by dx, dy. */
    fun moveLassoSelection(dx: Float, dy: Float) {
        if (lassoSelectedElements.isEmpty()) return
        val frame = currentFrame() ?: return
        for (element in lassoSelectedElements) {
            when (element) {
                is StrokeElement -> {
                    for (i in 0 until element.points.size step 3) {
                        element.points[i] += dx
                        element.points[i + 1] += dy
                    }
                }
                is ShapeElement -> {
                    element.startX += dx
                    element.startY += dy
                    element.endX += dx
                    element.endY += dy
                }
                is TextElement -> {
                    element.x += dx
                    element.y += dy
                }
                is ImageElement -> {
                    element.left += dx
                    element.top += dy
                }
            }
        }
    }

    fun clearLassoSelection() {
        lassoSelectedElements.clear()
    }

    fun hasLassoSelection(): Boolean = lassoSelectedElements.isNotEmpty()

    /** Hit-test: find the topmost element at (x, y) on the current layer. */
    fun selectElementAt(x: Float, y: Float): Boolean {
        val layer = project.layers.firstOrNull() ?: return false
        val frame = currentFrame() ?: return false
        val elements = frame.elementsFor(layer.id)
        // Check from top to bottom (last drawn is on top)
        for (i in elements.indices.reversed()) {
            val element = elements[i]
            if (elementHitTest(element, x, y)) {
                selectedElementId = element.id
                selectedElementLayerId = layer.id
                selectedStartX = x
                selectedStartY = y
                return true
            }
        }
        return false
    }

    private fun elementHitTest(element: Element, x: Float, y: Float): Boolean {
        return when (element) {
            is StrokeElement -> {
                // Check if point is near any stroke point
                for (i in 0 until element.points.size step 3) {
                    val ex = element.points[i]
                    val ey = element.points[i + 1]
                    val dist = (x - ex) * (x - ex) + (y - ey) * (y - ey)
                    if (dist <= (element.width / 2f + 10f) * (element.width / 2f + 10f)) {
                        return true
                    }
                }
                false
            }
            is ShapeElement -> {
                val left = Math.min(element.startX, element.endX)
                val top = Math.min(element.startY, element.endY)
                val right = Math.max(element.startX, element.endX)
                val bottom = Math.max(element.startY, element.endY)
                x >= left - 10f && x <= right + 10f && y >= top - 10f && y <= bottom + 10f
            }
            is TextElement -> {
                // Approximate text bounds
                val textWidth = element.text.length * element.fontSize * 0.6f
                x >= element.x - 10f && x <= element.x + textWidth + 10f &&
                    y >= element.y - element.fontSize - 10f && y <= element.y + 10f
            }
            is ImageElement -> {
                x >= element.left - 10f && x <= element.left + element.width + 10f &&
                    y >= element.top - 10f && y <= element.top + element.height + 10f
            }
        }
    }

    fun moveSelected(dx: Float, dy: Float) {
        if (selectedElementId == null || selectedElementLayerId == null) return
        val frame = currentFrame() ?: return
        val elements = frame.elementsFor(selectedElementLayerId!!)
        for (element in elements) {
            if (element.id == selectedElementId) {
                when (element) {
                    is StrokeElement -> {
                        for (i in 0 until element.points.size step 3) {
                            element.points[i] += dx
                            element.points[i + 1] += dy
                        }
                    }
                    is ShapeElement -> {
                        element.startX += dx
                        element.startY += dy
                        element.endX += dx
                        element.endY += dy
                    }
                    is TextElement -> {
                        element.x += dx
                        element.y += dy
                    }
                    is ImageElement -> {
                        element.left += dx
                        element.top += dy
                    }
                }
                break
            }
        }
    }

    fun clearSelection() {
        selectedElementId = null
        selectedElementLayerId = null
    }

    // ------------------------------------------------------------------
    // GLSurfaceView.Renderer
    // ------------------------------------------------------------------

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(1f, 1f, 1f, 1f)
        program = buildProgram()
        aPosition = GLES20.glGetAttribLocation(program, "aPosition")
        aTexCoord = GLES20.glGetAttribLocation(program, "aTexCoord")
        uResolution = GLES20.glGetUniformLocation(program, "uResolution")
        uColor = GLES20.glGetUniformLocation(program, "uColor")
        uTexture = GLES20.glGetUniformLocation(program, "uTexture")
        uUseTexture = GLES20.glGetUniformLocation(program, "uUseTexture")
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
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

        val canvasWidth = project.width.toFloat()
        val canvasHeight = project.height.toFloat()

        // Fit canvas in view (letterbox)
        val scale = min(
            viewWidth / canvasWidth,
            viewHeight / canvasHeight,
        )
        val dx = (viewWidth - canvasWidth * scale) / 2f
        val dy = (viewHeight - canvasHeight * scale) / 2f

        GLES20.glUniform2f(uResolution, canvasWidth, canvasHeight)

        // Background
        drawRect(0f, 0f, canvasWidth, canvasHeight, project.background, 1f)

        // Onion skin
        if (onionEnabled && project.frames.size > 1) {
            val current = project.frames[frameIndex]
            for (delta in -onionBefore..onionAfter) {
                if (delta == 0) continue
                val target = frameIndex + delta
                if (target < 0 || target >= project.frames.size) continue
                val fade = (1f - (Math.abs(delta) - 1) * 0.3f).coerceIn(0.25f, 1f)
                val alpha = onionOpacity * fade
                val tint = if (delta < 0) Color.argb(255, 255, 77, 109) else Color.argb(255, 61, 220, 151)
                drawFrame(project.frames[target], canvasWidth, canvasHeight, tint, alpha)
            }
        }

        // Current frame
        drawFrame(currentFrame() ?: project.frames.firstOrNull() ?: return, canvasWidth, canvasHeight, -1, 1f)

        // Live stroke / shape
        currentStroke?.let {
            drawStroke(it.points, it.color, it.width, it.opacity, canvasWidth, canvasHeight)
        }
        currentShape?.let {
            drawShape(it, canvasWidth, canvasHeight)
        }

        // Lasso path (while drawing)
        if (lassoActive && lassoPoints.size >= 2) {
            val vertices = ArrayList<Float>()
            for (i in lassoPoints.indices) {
                vertices.add(lassoPoints[i][0])
                vertices.add(lassoPoints[i][1])
            }
            // Close the loop
            vertices.add(lassoPoints.first()[0])
            vertices.add(lassoPoints.first()[1])
            drawLineLoop(vertices.toFloatArray(), Color.WHITE, 2f, 1f)
        }

        // Highlight lasso-selected elements
        for (element in lassoSelectedElements) {
            val cx = elementCenterX(element)
            val cy = elementCenterY(element)
            drawCircle(cx, cy, 6f, Color.argb(255, 255, 90, 60), 1f)
        }

        // Grid
        if (gridEnabled) {
            drawGrid(canvasWidth, canvasHeight)
        }

        // Playback advance
        if (playing && project.frames.size > 1) {
            val now = System.currentTimeMillis()
            if (now - lastFrameTime >= (1000 / project.fps).toLong()) {
                lastFrameTime = now
                frameIndex = (frameIndex + 1) % project.frames.size
                playTick++
        
            }
        }
    }

    private fun currentFrame(): Frame? =
        project.frames.getOrNull(frameIndex)

    private fun drawFrame(
        frame: Frame,
        canvasWidth: Float,
        canvasHeight: Float,
        tint: Int,
        alpha: Float,
    ) {
        for (layer in project.layers.reversed()) {
            if (!layer.visible) continue
            val elements = frame.content[layer.id] ?: continue
            val layerPaintAlpha = layer.opacity * alpha
            for (element in elements) {
                when (element) {
                    is StrokeElement -> {
                        val color = if (tint != -1) blendColors(tint, element.color) else element.color
                        drawStroke(element.points, color, element.width, element.opacity * layerPaintAlpha, canvasWidth, canvasHeight, element.eraser)
                    }
                    is ShapeElement -> {
                        val color = if (tint != -1) blendColors(tint, element.color) else element.color
                        drawShapeToCanvas(element, color, element.opacity * layerPaintAlpha, canvasWidth, canvasHeight)
                    }
                    is TextElement -> {
                        val color = if (tint != -1) blendColors(tint, element.color) else element.color
                        drawText(element, color, 1f * layerPaintAlpha, canvasWidth, canvasHeight)
                    }
                    is ImageElement -> {
                        drawImage(element, element.opacity * layerPaintAlpha, canvasWidth, canvasHeight)
                    }
                }
            }
        }
    }

    private fun drawStroke(
        points: List<Float>,
        color: Int,
        width: Float,
        opacity: Float,
        canvasWidth: Float,
        canvasHeight: Float,
        eraser: Boolean = false,
    ) {
        if (points.size < 2) return
        val vertices = ArrayList<Float>()
        val half = width / 2f
        for (i in 0 until points.size step 3) {
            val x = points[i]
            val y = points[i + 1]
            if (i + 3 < points.size) {
                val nx = points[i + 3]
                val ny = points[i + 4]
                var dx = nx - x
                var dy = ny - y
                val len = sqrt(dx * dx + dy * dy)
                if (len < 0.0001f) { dx = 0f; dy = 1f } else { dx /= len; dy /= len }
                val px = -dy * half
                val py = dx * half
                vertices.addAll(listOf(x + px, y + py, x - px, y - py))
            }
        }
        if (vertices.size < 4) return
        val finalColor = if (eraser) Color.WHITE else color
        drawStrip(vertices.toFloatArray(), finalColor, opacity)
    }

    private fun drawShapeToCanvas(
        element: ShapeElement,
        color: Int,
        opacity: Float,
        canvasWidth: Float,
        canvasHeight: Float,
    ) {
        val rect = RectF(element.startX, element.startY, element.endX, element.endY)
        rect.sort()
        when (element.kind) {
            ShapeKind.LINE -> drawLine(element.startX, element.startY, element.endX, element.endY, color, element.width, opacity)
            ShapeKind.RECTANGLE -> drawRect(rect.left, rect.top, rect.width(), rect.height(), color, opacity, filled = element.filled)
            ShapeKind.ELLIPSE -> drawOval(rect, color, opacity, filled = element.filled)
        }
    }

    private fun drawShape(shape: ShapeDraw, canvasWidth: Float, canvasHeight: Float) {
        when (shape.kind) {
            ShapeKind.LINE -> drawLine(shape.startX, shape.startY, shape.endX, shape.endY, shape.color, shape.width, shape.opacity)
            ShapeKind.RECTANGLE -> {
                val left = min(shape.startX, shape.endX)
                val top = min(shape.startY, shape.endY)
                drawRect(left, top, abs(shape.endX - shape.startX), abs(shape.endY - shape.startY), shape.color, shape.opacity, filled = false)
            }
            ShapeKind.ELLIPSE -> {
                val left = min(shape.startX, shape.endX)
                val top = min(shape.startY, shape.endY)
                drawOval(RectF(left, top, left + abs(shape.endX - shape.startX), top + abs(shape.endY - shape.startY)), shape.color, shape.opacity, filled = false)
            }
        }
    }

    private fun drawText(
        element: TextElement,
        color: Int,
        opacity: Float,
        canvasWidth: Float,
        canvasHeight: Float,
    ) {
        val textureId = textures[element.id] ?: createTextTexture(element).also { textures[element.id] = it }
        val paint = Paint().apply {
            textSize = element.fontSize
            typeface = if (element.bold) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
            setFakeBoldText(element.bold)
        }
        val bounds = RectF()
        paint.getTextBounds(element.text, 0, element.text.length, bounds.toAndroidRect())
        val w = bounds.width()
        val h = bounds.height()
        drawTexture(textureId, element.x, element.y, w, h, color, opacity)
    }

    private fun drawImage(
        element: ImageElement,
        opacity: Float,
        canvasWidth: Float,
        canvasHeight: Float,
    ) {
        val textureId = textures[element.id] ?: createImageTexture(element).also { textures[element.id] = it }
        drawTexture(textureId, element.left, element.top, element.width, element.height, Color.WHITE, opacity)
    }

    private fun drawGrid(canvasWidth: Float, canvasHeight: Float) {
        val spacing = min(canvasWidth, canvasHeight) / 8f
        val color = Color.argb(30, 0, 0, 0)
        var x = spacing
        while (x < canvasWidth) {
            drawLine(x, 0f, x, canvasHeight, color, 0.7f, 1f)
            x += spacing
        }
        var y = spacing
        while (y < canvasHeight) {
            drawLine(0f, y, canvasWidth, y, color, 0.7f, 1f)
            y += spacing
        }
    }

    // ------------------------------------------------------------------
    // Primitive drawing
    // ------------------------------------------------------------------

    private fun drawRect(
        x: Float, y: Float, w: Float, h: Float,
        color: Int, opacity: Float, filled: Boolean = false,
    ) {
        val vertices = if (filled) {
            floatArrayOf(
                x, y, x + w, y, x, y + h,
                x + w, y, x + w, y + h, x, y + h,
            )
        } else {
            floatArrayOf(
                x, y, x + w, y,
                x + w, y, x + w, y + h,
                x + w, y + h, x, y + h,
                x, y + h, x, y,
            )
        }
        drawStrip(vertices, color, opacity)
    }

    private fun drawLine(x1: Float, y1: Float, x2: Float, y2: Float, color: Int, width: Float, opacity: Float) {
        var dx = x2 - x1
        var dy = y2 - y1
        val len = sqrt(dx * dx + dy * dy)
        if (len < 0.0001f) { dx = 0f; dy = 1f } else { dx /= len; dy /= len }
        val px = -dy * width / 2f
        val py = dx * width / 2f
        val vertices = floatArrayOf(
            x1 + px, y1 + py, x1 - px, y1 - py,
            x2 + px, y2 + py, x2 - px, y2 - py,
        )
        drawStrip(vertices, color, opacity)
    }

    private fun drawLineLoop(points: FloatArray, color: Int, width: Float, opacity: Float) {
        val r = Color.red(color) / 255f
        val g = Color.green(color) / 255f
        val b = Color.blue(color) / 255f
        val a = Color.alpha(color) / 255f * opacity
        GLES20.glUniform4f(uColor, r, g, b, a)
        GLES20.glUniform1i(uUseTexture, 0)
        val buffer = makeBuffer(points)
        GLES20.glEnableVertexAttribArray(aPosition)
        GLES20.glVertexAttribPointer(aPosition, 2, GLES20.GL_FLOAT, false, 0, buffer)
        GLES20.glDrawArrays(GLES20.GL_LINE_LOOP, 0, points.size / 2)
        GLES20.glDisableVertexAttribArray(aPosition)
    }

    private fun drawCircle(cx: Float, cy: Float, radius: Float, color: Int, opacity: Float) {
        val segments = 32
        val vertices = ArrayList<Float>()
        for (i in 0 until segments) {
            val angle = 2f * Math.PI.toFloat() * i / segments
            vertices.add(cx + radius * cos(angle))
            vertices.add(cy + radius * sin(angle))
        }
        drawStrip(vertices.toFloatArray(), color, opacity)
    }

    private fun drawOval(rect: RectF, color: Int, opacity: Float, filled: Boolean = false) {
        val segments = 64
        val cx = rect.centerX()
        val cy = rect.centerY()
        val rx = rect.width() / 2f
        val ry = rect.height() / 2f
        val vertices = ArrayList<Float>()
        for (i in 0 until segments) {
            val a1 = 2f * Math.PI.toFloat() * i / segments
            val a2 = 2f * Math.PI.toFloat() * (i + 1) / segments
            val x1 = cx + rx * cos(a1)
            val y1 = cy + ry * sin(a1)
            val x2 = cx + rx * cos(a2)
            val y2 = cy + ry * sin(a2)
            if (filled) {
                vertices.addAll(listOf(cx, cy, x1, y1, x2, y2))
            } else {
                vertices.addAll(listOf(x1, y1, x2, y2))
            }
        }
        drawStrip(vertices.toFloatArray(), color, opacity)
    }

    private fun drawStrip(vertices: FloatArray, color: Int, opacity: Float) {
        val r = Color.red(color) / 255f
        val g = Color.green(color) / 255f
        val b = Color.blue(color) / 255f
        val a = Color.alpha(color) / 255f * opacity
        GLES20.glUniform4f(uColor, r, g, b, a)
        GLES20.glUniform1i(uUseTexture, 0)
        val buffer = makeBuffer(vertices)
        GLES20.glEnableVertexAttribArray(aPosition)
        GLES20.glVertexAttribPointer(aPosition, 2, GLES20.GL_FLOAT, false, 0, buffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertices.size / 2)
        GLES20.glDisableVertexAttribArray(aPosition)
    }

    private fun drawTexture(textureId: Int, x: Float, y: Float, w: Float, h: Float, color: Int, opacity: Float) {
        val r = Color.red(color) / 255f
        val g = Color.green(color) / 255f
        val b = Color.blue(color) / 255f
        val a = Color.alpha(color) / 255f * opacity
        GLES20.glUniform4f(uColor, r, g, b, a)
        GLES20.glUniform1i(uUseTexture, 1)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
        GLES20.glUniform1i(uTexture, 0)
        val vertices = floatArrayOf(
            x, y, x + w, y, x, y + h,
            x + w, y, x + w, y + h, x, y + h,
        )
        val texCoords = floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 0f, 1f, 1f, 0f, 1f)
        GLES20.glEnableVertexAttribArray(aPosition)
        GLES20.glVertexAttribPointer(aPosition, 2, GLES20.GL_FLOAT, false, 0, makeBuffer(vertices))
        GLES20.glEnableVertexAttribArray(aTexCoord)
        GLES20.glVertexAttribPointer(aTexCoord, 2, GLES20.GL_FLOAT, false, 0, makeBuffer(texCoords))
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)
        GLES20.glDisableVertexAttribArray(aPosition)
        GLES20.glDisableVertexAttribArray(aTexCoord)
    }

    // ------------------------------------------------------------------
    // Textures
    // ------------------------------------------------------------------

    private fun createTextTexture(element: TextElement): Int {
        val paint = Paint().apply {
            color = element.color
            textSize = element.fontSize
            typeface = if (element.bold) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
            setFakeBoldText(element.bold)
            isAntiAlias = true
        }
        val bounds = RectF()
        paint.getTextBounds(element.text, 0, element.text.length, bounds.toAndroidRect())
        val w = max(1, bounds.width().toInt())
        val h = max(1, bounds.height().toInt())
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        paint.color = element.color
        canvas.drawText(element.text, -bounds.left, -bounds.top + bounds.height(), paint)
        return uploadTexture(bitmap, true)
    }

    private fun createImageTexture(element: ImageElement): Int {
        val bitmap = decodeBitmap(element.pngBase64)
        if (bitmap == null) return -1
        return uploadTexture(bitmap, true).also { bitmap.recycle() }
    }

    private fun uploadTexture(bitmap: Bitmap, recycle: Boolean): Int {
        val textureIds = IntArray(1)
        GLES20.glGenTextures(1, textureIds, 0)
        val id = textureIds[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        if (recycle) bitmap.recycle()
        return id
    }

    // ------------------------------------------------------------------
    // Snapshots / encoding
    // ------------------------------------------------------------------

    fun renderFrame(frameIndex: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(project.width, project.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(project.background)
        val frames = project.frames
        if (frameIndex < 0 || frameIndex >= frames.size) return bitmap
        val frame = frames[frameIndex]
        for (layer in project.layers.reversed()) {
            if (!layer.visible) continue
            val elements = frame.content[layer.id] ?: continue
            val paint = Paint().apply { alpha = (layer.opacity * 255).toInt() }
            for (element in elements) {
                when (element) {
                    is StrokeElement -> drawElementToCanvas(canvas, element, paint)
                    is ShapeElement -> drawElementToCanvas(canvas, element, paint)
                    is TextElement -> drawElementToCanvas(canvas, element, paint)
                    is ImageElement -> drawElementToCanvas(canvas, element, paint)
                }
            }
        }
        return bitmap
    }

    private fun snapshotCurrentFrame(): Bitmap = renderFrame(frameIndex)

    private fun drawElementToCanvas(canvas: Canvas, element: Element, paint: Paint) {
        when (element) {
            is StrokeElement -> {
                paint.color = if (element.eraser) Color.TRANSPARENT else element.color
                paint.alpha = (element.opacity * 255).toInt()
                paint.strokeWidth = element.width
                paint.style = android.graphics.Paint.Style.STROKE
                paint.strokeCap = android.graphics.Paint.Cap.ROUND
                paint.strokeJoin = android.graphics.Paint.Join.ROUND
                paint.isAntiAlias = true
                val path = android.graphics.Path()
                var first = true
                for (i in 0 until element.points.size step 3) {
                    val x = element.points[i]
                    val y = element.points[i + 1]
                    if (first) { path.moveTo(x, y); first = false } else { path.lineTo(x, y) }
                }
                canvas.drawPath(path, paint)
            }
            is ShapeElement -> {
                paint.color = element.color
                paint.alpha = (element.opacity * 255).toInt()
                paint.strokeWidth = element.width
                paint.style = if (element.filled) android.graphics.Paint.Style.FILL else android.graphics.Paint.Style.STROKE
                paint.isAntiAlias = true
                when (element.kind) {
                    ShapeKind.LINE -> canvas.drawLine(element.startX, element.startY, element.endX, element.endY, paint)
                    ShapeKind.RECTANGLE -> canvas.drawRect(RectF(element.startX, element.startY, element.endX, element.endY), paint)
                    ShapeKind.ELLIPSE -> canvas.drawOval(RectF(element.startX, element.startY, element.endX, element.endY), paint)
                }
            }
            is TextElement -> {
                paint.color = element.color
                paint.textSize = element.fontSize
                paint.typeface = if (element.bold) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
                paint.setFakeBoldText(element.bold)
                paint.isAntiAlias = true
                canvas.drawText(element.text, element.x, element.y + paint.textSize, paint)
            }
            is ImageElement -> {
                val bitmap = decodeBitmap(element.pngBase64)
                if (bitmap != null) {
                    canvas.drawBitmap(bitmap, null, RectF(element.left, element.top, element.left + element.width, element.top + element.height), paint)
                    bitmap.recycle()
                }
            }
        }
    }

    private fun encodeBitmap(bitmap: Bitmap): String {
        val stream = java.io.ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        return android.util.Base64.encodeToString(stream.toByteArray(), android.util.Base64.DEFAULT)
    }

    private fun decodeBitmap(base64: String): Bitmap? {
        try {
            val bytes = android.util.Base64.decode(base64, android.util.Base64.DEFAULT)
            return android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            return null
        }
    }

    // ------------------------------------------------------------------
    // GL helpers
    // ------------------------------------------------------------------

    private fun makeBuffer(data: FloatArray): java.nio.FloatBuffer {
        val buffer = java.nio.ByteBuffer.allocateDirect(data.size * 4)
            .order(java.nio.ByteOrder.nativeOrder())
            .asFloatBuffer()
        buffer.put(data)
        buffer.position(0)
        return buffer
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            throw RuntimeException("Shader compile failed: ${GLES20.glGetShaderInfoLog(shader)}")
        }
        return shader
    }

    private fun buildProgram(): Int {
        val vertex = compileShader(GLES20.GL_VERTEX_SHADER, """
            attribute vec2 aPosition;
            attribute vec2 aTexCoord;
            uniform vec2 uResolution;
            varying vec2 vTexCoord;
            void main() {
                vec2 clip = aPosition / uResolution * 2.0 - 1.0;
                gl_Position = vec4(clip.x, -clip.y, 0.0, 1.0);
                vTexCoord = aTexCoord;
            }
        """)
        val fragment = compileShader(GLES20.GL_FRAGMENT_SHADER, """
            precision mediump float;
            uniform vec4 uColor;
            uniform int uUseTexture;
            uniform sampler2D uTexture;
            varying vec2 vTexCoord;
            void main() {
                vec4 color = uColor;
                if (uUseTexture == 1) {
                    color *= texture2D(uTexture, vTexCoord);
                }
                gl_FragColor = color;
            }
        """)
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vertex)
        GLES20.glAttachShader(program, fragment)
        GLES20.glLinkProgram(program)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            throw RuntimeException("Link failed: ${GLES20.glGetProgramInfoLog(program)}")
        }
        return program
    }

    // ------------------------------------------------------------------
    // Internal data classes
    // ------------------------------------------------------------------

    private data class StrokeData(
        val points: MutableList<Float>,
        val color: Int,
        val width: Float,
        val opacity: Float,
        val eraser: Boolean,
    ) {
        fun toElement(): StrokeElement = StrokeElement(
            points = points.toMutableList(),
            pressures = mutableListOf(),
            color = color,
            width = width,
            opacity = opacity,
            eraser = eraser,
            smooth = true,
        )
    }

    private data class ShapeDraw(
        var kind: ShapeKind,
        var startX: Float,
        var startY: Float,
        var endX: Float,
        var endY: Float,
        val color: Int,
        val width: Float,
        val opacity: Float,
    )

    private fun RectF.toAndroidRect(): android.graphics.Rect =
        android.graphics.Rect((left).toInt(), (top).toInt(), (right).toInt(), (bottom).toInt())

    private fun blendColors(tint: Int, base: Int): Int {
        val tr = Color.red(tint) / 255f
        val tg = Color.green(tint) / 255f
        val tb = Color.blue(tint) / 255f
        val br = Color.red(base) / 255f
        val bg = Color.green(base) / 255f
        val bb = Color.blue(base) / 255f
        val ba = Color.alpha(base) / 255f
        return Color.argb(
            (ba * 255).toInt(),
            (br * tr * 255).toInt(),
            (bg * tg * 255).toInt(),
            (bb * tb * 255).toInt(),
        )
    }
}
