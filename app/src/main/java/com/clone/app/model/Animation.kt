package com.clone.app.model

import org.json.JSONArray
import org.json.JSONObject

/** Blend modes for layer compositing. */
enum class BlendMode(val blendName: String) {
    SRC_OVER("Normal"),
    MULTIPLY("Multiply"),
    SCREEN("Screen"),
    OVERLAY("Overlay"),
    DARKEN("Darken"),
    LIGHTEN("Lighten"),
    ADD("Add/Glow"),
    DIFFERENCE("Difference");

    companion object {
        fun fromName(name: String): BlendMode =
            values().firstOrNull { it.blendName == name } ?: SRC_OVER
    }
}

/**
 * One drawable item inside a layer.
 */
sealed class Element {
    abstract val id: String
    abstract fun copy(): Element
    abstract fun toJson(): JSONObject

    companion object {
        fun fromJson(json: JSONObject): Element = when (json.getString("type")) {
            "stroke" -> StrokeElement.fromJson(json)
            "shape" -> ShapeElement.fromJson(json)
            "text" -> TextElement.fromJson(json)
            "image" -> ImageElement.fromJson(json)
            else -> throw IllegalArgumentException("Unknown element type")
        }
    }
}

/** Freehand brush or eraser stroke. Points are stored as flat x,y,pressure triples. */
class StrokeElement(
    override val id: String = newId(),
    val points: MutableList<Float> = mutableListOf(),
    val pressures: MutableList<Float> = mutableListOf(),
    val color: Int,
    val width: Float,
    val opacity: Float = 1f,
    val eraser: Boolean = false,
    val smooth: Boolean = true,
) : Element() {
    fun addPoint(x: Float, y: Float, pressure: Float) {
        points.add(x)
        points.add(y)
        pressures.add(pressure)
    }

    override fun copy(): Element = StrokeElement(
        id = id,
        points = points.toMutableList(),
        pressures = pressures.toMutableList(),
        color = color,
        width = width,
        opacity = opacity,
        eraser = eraser,
        smooth = smooth,
    )

    override fun toJson(): JSONObject = JSONObject().apply {
        put("type", "stroke")
        put("id", id)
        put("points", JSONArray(points))
        put("pressures", JSONArray(pressures))
        put("color", color)
        put("width", width.toDouble())
        put("opacity", opacity.toDouble())
        put("eraser", eraser)
        put("smooth", smooth)
    }

    companion object {
        fun fromJson(json: JSONObject): StrokeElement {
            val pointsJson = json.getJSONArray("points")
            val pressuresJson = json.optJSONArray("pressures") ?: JSONArray()
            val points = MutableList(pointsJson.length()) { pointsJson.getDouble(it).toFloat() }
            val pressures =
                MutableList(pressuresJson.length()) { pressuresJson.getDouble(it).toFloat() }
            return StrokeElement(
                id = json.getString("id"),
                points = points,
                pressures = pressures,
                color = json.getInt("color"),
                width = json.getDouble("width").toFloat(),
                opacity = json.optDouble("opacity", 1.0).toFloat(),
                eraser = json.optBoolean("eraser", false),
                smooth = json.optBoolean("smooth", true),
            )
        }
    }
}

enum class ShapeKind { LINE, RECTANGLE, ELLIPSE }

class ShapeElement(
    override val id: String = newId(),
    val kind: ShapeKind,
    var startX: Float,
    var startY: Float,
    var endX: Float,
    var endY: Float,
    val color: Int,
    val width: Float,
    val opacity: Float = 1f,
    val filled: Boolean = false,
) : Element() {
    override fun copy(): Element = ShapeElement(
        id = newId(),
        kind = kind,
        startX = startX,
        startY = startY,
        endX = endX,
        endY = endY,
        color = color,
        width = width,
        opacity = opacity,
        filled = filled,
    )

    override fun toJson(): JSONObject = JSONObject().apply {
        put("type", "shape")
        put("id", id)
        put("kind", kind.name)
        put("startX", startX.toDouble())
        put("startY", startY.toDouble())
        put("endX", endX.toDouble())
        put("endY", endY.toDouble())
        put("color", color)
        put("width", width.toDouble())
        put("opacity", opacity.toDouble())
        put("filled", filled)
    }

    companion object {
        fun fromJson(json: JSONObject): ShapeElement = ShapeElement(
            id = json.getString("id"),
            kind = ShapeKind.valueOf(json.getString("kind")),
            startX = json.getDouble("startX").toFloat(),
            startY = json.getDouble("startY").toFloat(),
            endX = json.getDouble("endX").toFloat(),
            endY = json.getDouble("endY").toFloat(),
            color = json.getInt("color"),
            width = json.getDouble("width").toFloat(),
            opacity = json.optDouble("opacity", 1.0).toFloat(),
            filled = json.optBoolean("filled", false),
        )
    }
}

class TextElement(
    override val id: String = newId(),
    val text: String,
    var x: Float,
    var y: Float,
    val color: Int,
    val fontSize: Float,
    val bold: Boolean = false,
    val italic: Boolean = false,
) : Element() {
    override fun copy(): Element = TextElement(
        id = newId(),
        text = text,
        x = x,
        y = y,
        color = color,
        fontSize = fontSize,
        bold = bold,
        italic = italic,
    )

    override fun toJson(): JSONObject = JSONObject().apply {
        put("type", "text")
        put("id", id)
        put("text", text)
        put("x", x.toDouble())
        put("y", y.toDouble())
        put("color", color)
        put("fontSize", fontSize.toDouble())
        put("bold", bold)
        put("italic", italic)
    }

    companion object {
        fun fromJson(json: JSONObject): TextElement = TextElement(
            id = json.getString("id"),
            text = json.getString("text"),
            x = json.getDouble("x").toFloat(),
            y = json.getDouble("y").toFloat(),
            color = json.getInt("color"),
            fontSize = json.getDouble("fontSize").toFloat(),
            bold = json.optBoolean("bold", false),
            italic = json.optBoolean("italic", false),
        )
    }
}

/** Raster element (imported picture, text baked to a bitmap or a fill result). */
class ImageElement(
    override val id: String = newId(),
    val pngBase64: String,
    var left: Float,
    var top: Float,
    val width: Float,
    val height: Float,
    val opacity: Float = 1f,
) : Element() {
    override fun copy(): Element = ImageElement(
        id = newId(),
        pngBase64 = pngBase64,
        left = left,
        top = top,
        width = width,
        height = height,
        opacity = opacity,
    )

    override fun toJson(): JSONObject = JSONObject().apply {
        put("type", "image")
        put("id", id)
        put("png", pngBase64)
        put("left", left.toDouble())
        put("top", top.toDouble())
        put("width", width.toDouble())
        put("height", height.toDouble())
        put("opacity", opacity.toDouble())
    }

    companion object {
        fun fromJson(json: JSONObject): ImageElement = ImageElement(
            id = json.getString("id"),
            pngBase64 = json.getString("png"),
            left = json.getDouble("left").toFloat(),
            top = json.getDouble("top").toFloat(),
            width = json.getDouble("width").toFloat(),
            height = json.getDouble("height").toFloat(),
            opacity = json.optDouble("opacity", 1.0).toFloat(),
        )
    }
}

/** Metadata for a layer. Drawings live per frame, keyed by layer id. */
class LayerInfo(
    val id: String = newId(),
    var name: String,
    var visible: Boolean = true,
    var locked: Boolean = false,
    var opacity: Float = 1f,
    var blendMode: BlendMode = BlendMode.SRC_OVER,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("visible", visible)
        put("locked", locked)
        put("opacity", opacity.toDouble())
        put("blendMode", blendMode.name)
    }

    companion object {
        fun fromJson(json: JSONObject): LayerInfo = LayerInfo(
            id = json.getString("id"),
            name = json.getString("name"),
            visible = json.optBoolean("visible", true),
            locked = json.optBoolean("locked", false),
            opacity = json.optDouble("opacity", 1.0).toFloat(),
            blendMode = BlendMode.fromName(json.optString("blendMode", "srcOver")),
        )
    }
}

/** One animation frame. [hold] is how many playback ticks it stays visible. */
class Frame(
    val id: String = newId(),
    var hold: Int = 1,
    val content: MutableMap<String, MutableList<Element>> = mutableMapOf(),
) {
    fun elementsFor(layerId: String): MutableList<Element> =
        content.getOrPut(layerId) { mutableListOf() }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("hold", hold)
        val contentJson = JSONObject()
        content.forEach { (layerId, elements) ->
            contentJson.put(layerId, JSONArray().apply {
                elements.forEach { put(it.toJson()) }
            })
        }
        put("content", contentJson)
    }

    companion object {
        fun fromJson(json: JSONObject): Frame {
            val frame = Frame(
                id = json.getString("id"),
                hold = json.optInt("hold", 1),
            )
            val content = json.optJSONObject("content") ?: JSONObject()
            content.keys().forEach { layerId ->
                val array = content.getJSONArray(layerId)
                val list = mutableListOf<Element>()
                for (i in 0 until array.length()) {
                    list.add(Element.fromJson(array.getJSONObject(i)))
                }
                frame.content[layerId] = list
            }
            return frame
        }
    }
}

class AnimationProject(
    val id: String = newId(),
    var name: String,
    val width: Int,
    val height: Int,
    var fps: Float = 12f,
    var background: Int = 0xFFFFFFFF.toInt(),
    val layers: MutableList<LayerInfo> = mutableListOf(),
    val frames: MutableList<Frame> = mutableListOf(),
    var createdAt: Long = System.currentTimeMillis(),
    var updatedAt: Long = System.currentTimeMillis(),
) {
    companion object {
        fun empty(
            name: String,
            width: Int = 1920,
            height: Int = 1080,
            fps: Float = 12f,
        ): AnimationProject {
            val layer = LayerInfo(name = "Layer 1")
            val project = AnimationProject(
                name = name,
                width = width,
                height = height,
                fps = fps,
            )
            project.layers.add(layer)
            val frame = Frame()
            frame.content[layer.id] = mutableListOf()
            project.frames.add(frame)
            return project
        }

        fun fromJson(json: JSONObject): AnimationProject {
            val project = AnimationProject(
                id = json.getString("id"),
                name = json.getString("name"),
                width = json.getInt("width"),
                height = json.getInt("height"),
                fps = json.optDouble("fps", 12.0).toFloat(),
                background = json.optLong("background", 0xFFFFFFFF).toInt(),
                createdAt = json.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = json.optLong("updatedAt", System.currentTimeMillis()),
            )
            val layers = json.getJSONArray("layers")
            for (i in 0 until layers.length()) {
                project.layers.add(LayerInfo.fromJson(layers.getJSONObject(i)))
            }
            val frames = json.getJSONArray("frames")
            for (i in 0 until frames.length()) {
                project.frames.add(Frame.fromJson(frames.getJSONObject(i)))
            }
            return project
        }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("version", 1)
        put("id", id)
        put("name", name)
        put("width", width)
        put("height", height)
        put("fps", fps.toDouble())
        put("background", background)
        put("createdAt", createdAt)
        put("updatedAt", updatedAt)
        put("layers", JSONArray().apply { layers.forEach { put(it.toJson()) } })
        put("frames", JSONArray().apply { frames.forEach { put(it.toJson()) } })
    }

    fun duplicate(newName: String = "$name copy"): AnimationProject {
        val json = toJson()
        json.put("id", newId())
        json.put("name", newName)
        json.put("createdAt", System.currentTimeMillis())
        json.put("updatedAt", System.currentTimeMillis())
        return fromJson(json)
    }

    fun durationTicks(): Int = frames.sumOf { it.hold }

    fun durationSeconds(): Float = durationTicks() / fps
}

private var counter = 0

fun newId(): String {
    counter++
    return "${System.currentTimeMillis()}_$counter"
}
