package com.clone.app

import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.widget.AppCompatSeekBar
import com.clone.app.model.ShapeKind
import com.clone.app.state.EditorController

class BrushSettingsSheet private constructor(
    private val context: Context,
    private val controller: EditorController,
) : Dialog(context, R.style.Theme_Clone_DialogBottomSheet) {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.sheet_brush_settings)

        val sizeBar = findViewById<AppCompatSeekBar>(R.id.sizeBar)
        val sizeText = findViewById<TextView>(R.id.sizeText)
        val opacityBar = findViewById<AppCompatSeekBar>(R.id.opacityBar)
        val opacityText = findViewById<TextView>(R.id.opacityText)
        val pressureSwitch = findViewById<Switch>(R.id.pressureSwitch)
        val smoothingSwitch = findViewById<Switch>(R.id.smoothingSwitch)
        val mirrorSwitch = findViewById<Switch>(R.id.mirrorSwitch)

        sizeBar.progress = controller.getBrushWidth().toInt()
        sizeText.text = "${sizeBar.progress} px"
        opacityBar.progress = (controller.getBrushOpacity() * 100).toInt()
        opacityText.text = "${opacityBar.progress}%"
        pressureSwitch.isChecked = controller.isPressureEnabled()
        smoothingSwitch.isChecked = controller.isSmoothingEnabled()
        mirrorSwitch.isChecked = controller.isMirrorEnabled()

        sizeBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    controller.setBrushWidth(progress.toFloat())
                    sizeText.text = "$progress px"
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar) {}
            override fun onStopTrackingTouch(seekBar: SeekBar) {}
        })

        opacityBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    controller.setBrushOpacity(progress / 100f)
                    opacityText.text = "$progress%"
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar) {}
            override fun onStopTrackingTouch(seekBar: SeekBar) {}
        })

        pressureSwitch.setOnCheckedChangeListener { _, checked ->
            controller.togglePressure()
        }
        smoothingSwitch.setOnCheckedChangeListener { _, checked ->
            controller.toggleSmoothing()
        }
        mirrorSwitch.setOnCheckedChangeListener { _, checked ->
            controller.toggleMirror()
        }

        // Shape settings (only visible for shapes tool)
        val shapeSection = findViewById<View>(R.id.shapeSection)
        shapeSection.visibility = if (controller.getTool() == 3) View.VISIBLE else View.GONE

        val lineBtn = findViewById<Button>(R.id.shapeLine)
        val rectBtn = findViewById<Button>(R.id.shapeRect)
        val ellipseBtn = findViewById<Button>(R.id.shapeEllipse)
        val filledSwitch = findViewById<Switch>(R.id.shapeFilled)

        // Current shape kind - we need to track this in the controller
        // For now, default to line
        var currentKind = ShapeKind.LINE
        updateShapeButtons(lineBtn, rectBtn, ellipseBtn, currentKind)

        lineBtn.setOnClickListener {
            currentKind = ShapeKind.LINE
            updateShapeButtons(lineBtn, rectBtn, ellipseBtn, currentKind)
        }
        rectBtn.setOnClickListener {
            currentKind = ShapeKind.RECTANGLE
            updateShapeButtons(lineBtn, rectBtn, ellipseBtn, currentKind)
        }
        ellipseBtn.setOnClickListener {
            currentKind = ShapeKind.ELLIPSE
            updateShapeButtons(lineBtn, rectBtn, ellipseBtn, currentKind)
        }

        filledSwitch.setOnCheckedChangeListener { _, checked ->
            // Toggle filled - stored in controller shape settings
        }

        findViewById<Button>(R.id.doneBrush).setOnClickListener { dismiss() }
    }

    private fun updateShapeButtons(line: Button, rect: Button, ellipse: Button, kind: ShapeKind) {
        val selectedColor = context.getColor(R.color.accent)
        val unselectedColor = context.getColor(R.color.text_muted)
        line.setTextColor(if (kind == ShapeKind.LINE) selectedColor else unselectedColor)
        rect.setTextColor(if (kind == ShapeKind.RECTANGLE) selectedColor else unselectedColor)
        ellipse.setTextColor(if (kind == ShapeKind.ELLIPSE) selectedColor else unselectedColor)
    }

    companion object {
        fun show(context: Context, controller: EditorController) {
            BrushSettingsSheet(context, controller).show()
        }
    }
}
