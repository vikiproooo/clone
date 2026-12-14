package com.clone.app

import android.app.AlertDialog
import android.content.DialogInterface
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.clone.app.model.AnimationProject
import com.clone.app.model.BlendMode
import com.clone.app.state.EditorController

class EditorActivity : AppCompatActivity() {
    private lateinit var drawingView: DrawingView
    private lateinit var controller: EditorController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_editor)

        val projectId = intent.getStringExtra("projectId")
        val project: AnimationProject = if (projectId != null) {
            // Load from store - simplified: create new for now
            AnimationProject.empty("Loaded Project")
        } else {
            AnimationProject.empty("Untitled")
        }

        controller = EditorController(project)
        drawingView = findViewById(R.id.drawingView)
        drawingView.setController(controller)

        // Controller listener to refresh UI when state changes
        controller.addListener {
            runOnUiThread {
                updateTitle()
                updateLayerLabel()
            }
        }

        findViewById<Button>(R.id.backButton).setOnClickListener { finish() }
        findViewById<Button>(R.id.undoButton).setOnClickListener {
            controller.undo()
            drawingView.undo()
        }
        findViewById<Button>(R.id.redoButton).setOnClickListener {
            controller.redo()
            drawingView.redo()
        }
        findViewById<Button>(R.id.playButton).setOnClickListener {
            controller.togglePlayback()
            updatePlayButton()
        }
        findViewById<Button>(R.id.addFrameButton).setOnClickListener {
            controller.addFrame()
            drawingView.addFrame()
        }

        // Color swatch
        findViewById<View>(R.id.colorSwatch).setOnClickListener {
            ColorPickerSheet.show(this, controller)
            updateColorSwatch()
        }

        // Brush size - opens brush settings
        findViewById<TextView>(R.id.brushSizeLabel).setOnClickListener {
            BrushSettingsSheet.show(this, controller)
        }

        // Layers
        findViewById<TextView>(R.id.layerLabel).setOnClickListener {
            LayersSheet.show(this, controller)
        }

        setupTools()
        updateTitle()
        updateLayerLabel()
        updateColorSwatch()
    }

    override fun onResume() {
        super.onResume()
        drawingView.onResume()
    }

    override fun onPause() {
        drawingView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        controller.dispose()
        super.onDestroy()
    }

    private fun setupTools() {
        val tools = listOf("Brush", "Eraser", "Fill", "Shapes", "Text", "Lasso", "Pick", "Move")
        val row = findViewById<LinearLayout>(R.id.toolRow)
        tools.forEachIndexed { index, name ->
            val button = Button(this).apply {
                text = name
                setTextColor(
                    if (index == 0)
                        getColor(R.color.accent)
                    else
                        getColor(R.color.text_muted),
                )
                setBackgroundColor(Color.TRANSPARENT)
                minWidth = 0
                minimumWidth = 0
                setPadding(20, 0, 20, 0)
                textSize = 12f
                setOnClickListener {
                    controller.setTool(index)
                    drawingView.setTool(index)
                    for (i in 0 until row.childCount) {
                        val b = row.getChildAt(i) as Button
                        b.setTextColor(
                            if (i == index)
                                getColor(R.color.accent)
                            else
                                getColor(R.color.text_muted),
                        )
                    }
                }
            }
            row.addView(button)
        }
    }

    private fun updateTitle() {
        title = controller.getProjectName()
    }

    private fun updateLayerLabel() {
        val layer = controller.getCurrentLayer()
        val text = if (layer != null) "${layer.name}" else "Layer"
        findViewById<TextView>(R.id.layerLabel).text = text
    }

    private fun updateColorSwatch() {
        val swatch = findViewById<View>(R.id.colorSwatch)
        swatch.setBackgroundColor(controller.getColor())
    }

    private fun updatePlayButton() {
        val btn = findViewById<Button>(R.id.playButton)
        btn.text = if (controller.isPlaying()) "⏸" else "▶"
    }
}
