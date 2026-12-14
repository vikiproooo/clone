package com.clone.app

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.widget.AppCompatSeekBar
import com.clone.app.state.EditorController

class ColorPickerSheet private constructor(
    private val context: Context,
    private val controller: EditorController,
) : Dialog(context, R.style.Theme_Clone_DialogBottomSheet) {

    private var hue = 0f
    private var saturation = 1f
    private var value = 1f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.sheet_color_picker)

        val hsv = FloatArray(3)
        Color.colorToHSV(controller.getColor(), hsv)
        hue = hsv[0]
        saturation = hsv[1]
        value = hsv[2]

        val svView = findViewById<SVView>(R.id.svView)
        val hueView = findViewById<View>(R.id.hueView)
        val opacityBar = findViewById<AppCompatSeekBar>(R.id.opacityBar)
        val opacityText = findViewById<TextView>(R.id.opacityText)
        val colorPreview = findViewById<View>(R.id.colorPreview)

        opacityBar.progress = (controller.getBrushOpacity() * 100).toInt()
        opacityText.text = "${opacityBar.progress}%"

        svView.setHue(hue)
        svView.setSV(saturation, value)
        svView.onColorChanged = { s, v ->
            saturation = s
            value = v
            applyColor()
        }

        hueView.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    val w = hueView.width.toFloat()
                    hue = (event.x / w * 360f).coerceIn(0f, 360f)
                    svView.setHue(hue)
                    applyColor()
                    true
                }
                else -> false
            }
        }

        opacityBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    controller.setBrushOpacity(progress / 100f)
                    opacityText.text = "$progress%"
                    applyColor()
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar) {}
            override fun onStopTrackingTouch(seekBar: SeekBar) {}
        })

        findViewById<Button>(R.id.doneColor).setOnClickListener { dismiss() }

        applyColor()
    }

    private fun applyColor() {
        val color = Color.HSVToColor(floatArrayOf(hue, saturation, value))
        val alpha = (controller.getBrushOpacity() * 255).toInt()
        val finalColor = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
        controller.setColor(finalColor)
        findViewById<View>(R.id.colorPreview).setBackgroundColor(finalColor)
    }

    companion object {
        fun show(context: Context, controller: EditorController) {
            ColorPickerSheet(context, controller).show()
        }
    }
}

/** Saturation/value square view. */
class SVView @JvmOverloads constructor(
    context: Context,
    attrs: android.util.AttributeSet? = null,
) : androidx.appcompat.widget.AppCompatImageView(context, attrs) {

    private var hue = 0f
    private var saturation = 1f
    private var value = 1f
    private var onColorChanged: ((Float, Float) -> Unit)? = null
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

    init {
        setScaleType(android.widget.ImageView.ScaleType.FIT_XY)
    }

    fun setHue(h: Float) {
        hue = h
        updateBitmap()
    }

    fun setSV(s: Float, v: Float) {
        saturation = s
        value = v
        invalidate()
    }

    private fun updateBitmap() {
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return
        val bitmap = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        // Top gradient: white to hue color
        val topShader = android.graphics.LinearGradient(
            0f, 0f, w.toFloat(), 0f,
            intArrayOf(Color.WHITE, Color.HSVToColor(floatArrayOf(hue, 1f, 1f))),
            null, Shader.TileMode.CLAMP,
        )
        // Overlay: black gradient bottom
        val bottomShader = android.graphics.LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(0x00000000, Color.BLACK),
            null, Shader.TileMode.CLAMP,
        )
        paint.shader = topShader
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = bottomShader
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        setImageBitmap(bitmap)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val w = width.toFloat()
                val h = height.toFloat()
                saturation = (event.x / w).coerceIn(0f, 1f)
                value = (1f - event.y / h).coerceIn(0f, 1f)
                onColorChanged?.invoke(saturation, value)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        // Draw selector dot
        val w = width.toFloat()
        val h = height.toFloat()
        val x = saturation * w
        val y = (1f - value) * h
        paint.shader = null
        paint.color = Color.WHITE
        paint.strokeWidth = 4f
        paint.style = android.graphics.Paint.Style.STROKE
        canvas.drawCircle(x, y, 10f, paint)
        paint.color = Color.HSVToColor(floatArrayOf(hue, saturation, value))
        paint.style = android.graphics.Paint.Style.FILL
        canvas.drawCircle(x, y, 6f, paint)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateBitmap()
    }
}
