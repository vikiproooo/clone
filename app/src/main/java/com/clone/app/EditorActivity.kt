package com.clone.app

import android.app.AlertDialog
import android.content.DialogInterface
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.clone.app.model.AnimationProject
import com.clone.app.model.BlendMode
import com.clone.app.model.Frame
import com.clone.app.model.LayerInfo
import com.clone.app.state.EditorController
import com.clone.app.storage.ProjectStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class EditorActivity : AppCompatActivity() {
    private lateinit var drawingView: DrawingView
    private lateinit var controller: EditorController
    private lateinit var store: ProjectStore
    private val scope = CoroutineScope(Dispatchers.Main)
    private var job: Job? = null
    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { importImageFromUri(it) }
    }

    private val timelineItems = mutableListOf<View>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_editor)

        store = ProjectStore(this)

        val projectId = intent.getStringExtra("projectId")
        if (projectId != null) {
            job = scope.launch {
                val loaded = withContext(Dispatchers.Default) {
                    store.loadAll().firstOrNull { it.id == projectId }
                }
                if (loaded != null) {
                    runOnUiThread {
                        initEditor(loaded)
                    }
                } else {
                    finish()
                }
            }
        } else {
            initEditor(AnimationProject.empty("Untitled"))
        }
    }

    private fun initEditor(project: AnimationProject) {
        controller = EditorController(project)
        drawingView = findViewById(R.id.drawingView)
        drawingView.setController(controller)

        controller.addListener {
            runOnUiThread {
                updateTitle()
                updateLayerLabel()
                rebuildTimeline()
            }
        }

        findViewById<Button>(R.id.backButton).setOnClickListener {
            saveProject()
            finish()
        }
        findViewById<Button>(R.id.undoButton).setOnClickListener {
            controller.undo()
            drawingView.undo()
        }
        findViewById<Button>(R.id.redoButton).setOnClickListener {
            controller.redo()
            drawingView.redo()
        }
        findViewById<Button>(R.id.exportButton).setOnClickListener {
            ExportSheet.show(this, controller, drawingView)
        }
        findViewById<Button>(R.id.settingsButton).setOnClickListener {
            showProjectSettings()
        }
        findViewById<Button>(R.id.playButton).setOnClickListener {
            controller.togglePlayback()
            updatePlayButton()
        }
        findViewById<Button>(R.id.addFrameButton).setOnClickListener {
            controller.addFrame()
            drawingView.addFrame()
        }
        findViewById<Button>(R.id.dupFrameButton).setOnClickListener {
            controller.duplicateFrame()
            drawingView.duplicateFrame()
        }
        findViewById<Button>(R.id.delFrameButton).setOnClickListener {
            controller.deleteFrame()
            drawingView.deleteFrame()
        }
        findViewById<Button>(R.id.importImageButton).setOnClickListener {
            pickImage()
        }

        findViewById<View>(R.id.colorSwatch).setOnClickListener {
            ColorPickerSheet.show(this, controller)
            updateColorSwatch()
        }

        findViewById<TextView>(R.id.brushSizeLabel).setOnClickListener {
            BrushSettingsSheet.show(this, controller)
        }

        findViewById<TextView>(R.id.layerLabel).setOnClickListener {
            LayersSheet.show(this, controller)
        }

        findViewById<Button>(R.id.onionButton).setOnClickListener {
            controller.toggleOnionSkin()
            drawingView.toggleOnionSkin()
            updateOnionButton()
        }

        findViewById<Button>(R.id.gridButton).setOnClickListener {
            controller.toggleGrid()
            drawingView.toggleGrid()
            updateGridButton()
        }

        setupTools()
        updateTitle()
        updateLayerLabel()
        updateColorSwatch()
        updateOnionButton()
        updateGridButton()
        rebuildTimeline()
    }

    override fun onResume() {
        super.onResume()
        drawingView.onResume()
    }

    override fun onPause() {
        drawingView.onPause()
        super.onPause()
    }

    private fun setupTools() {
        val tools = listOf("Brush", "Eraser", "Fill", "Shapes", "Text", "Lasso", "Pick", "Move")
        val row = findViewById<LinearLayout>(R.id.toolRow)
        tools.forEachIndexed { index, name ->
            val button = Button(this).apply {
                text = name
                setTextColor(
                    if (index == 0) getColor(R.color.accent) else getColor(R.color.text_muted),
                )
                setBackgroundColor(Color.TRANSPARENT)
                minWidth = 0
                minimumWidth = 0
                setPadding(20, 0, 20, 0)
                textSize = 12f
                setOnClickListener {
                    if (index == 4) {
                        // Text tool: show text entry dialog
                        showTextDialog()
                    } else {
                        controller.setTool(index)
                        drawingView.setTool(index)
                    }
                    for (i in 0 until row.childCount) {
                        val b = row.getChildAt(i) as Button
                        b.setTextColor(
                            if (i == index) getColor(R.color.accent) else getColor(R.color.text_muted),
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
        findViewById<TextView>(R.id.layerLabel).text = if (layer != null) layer.name else "Layer"
    }

    private fun updateColorSwatch() {
        findViewById<View>(R.id.colorSwatch).setBackgroundColor(controller.getColor())
    }

    private fun updatePlayButton() {
        findViewById<Button>(R.id.playButton).text = if (controller.isPlaying()) "⏸" else "▶"
    }

    private fun updateOnionButton() {
        val btn = findViewById<Button>(R.id.onionButton)
        btn.setTextColor(
            if (controller.isOnionEnabled()) getColor(R.color.accent) else getColor(R.color.text_muted),
        )
    }

    private fun updateGridButton() {
        val btn = findViewById<Button>(R.id.gridButton)
        btn.setTextColor(
            if (controller.isGridEnabled()) getColor(R.color.accent) else getColor(R.color.text_muted),
        )
    }

    private fun rebuildTimeline() {
        val row = findViewById<LinearLayout>(R.id.timelineRow)
        row.removeAllViews()
        timelineItems.clear()

        val project = controller.getProject()
        for (i in project.frames.indices) {
            val item = LayoutInflater.from(this)
                .inflate(R.layout.item_timeline_frame, row, false) as FrameLayout
            val thumb = item.findViewById<ImageView>(R.id.frameThumbnail)
            val selected = item.findViewById<View>(R.id.frameSelected)
            val number = item.findViewById<TextView>(R.id.frameNumber)
            val hold = item.findViewById<TextView>(R.id.frameHold)

            number.text = (i + 1).toString()
            val frame = project.frames[i]
            hold.text = if (frame.hold > 1) "×${frame.hold}" else ""

            // Render thumbnail
            val bm = Bitmap.createBitmap(project.width, project.height, Bitmap.Config.ARGB_8888)
            // We'd render here, but for now show a placeholder
            thumb.setImageDrawable(BitmapDrawable(resources, bm))

            val isSelected = i == controller.getFrameIndex()
            selected.alpha = if (isSelected) 0.3f else 0f

            item.setOnClickListener {
                controller.selectFrame(i)
                drawingView.selectFrame(i)
                rebuildTimeline()
            }
            item.setOnLongClickListener {
                showFrameActions(i)
                true
            }

            row.addView(item)
            timelineItems.add(item)
        }
    }

    private fun pickImage() {
        pickImageLauncher.launch("image/*")
    }

    private fun importImageFromUri(uri: Uri) {
        try {
            val inputStream = contentResolver.openInputStream(uri)
            val bitmap = android.graphics.BitmapFactory.decodeStream(inputStream)
            inputStream?.close()
            if (bitmap == null) return

            val project = controller.getProject()
            val maxWidth = project.width
            val maxHeight = project.height
            val scaled = Bitmap.createScaledBitmap(bitmap, maxWidth, maxHeight, true)
            bitmap.recycle()

            val baos = java.io.ByteArrayOutputStream()
            scaled.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, baos)
            val base64 = android.util.Base64.encodeToString(baos.toByteArray(), android.util.Base64.DEFAULT)
            scaled.recycle()

            val element = com.clone.app.model.ImageElement(
                pngBase64 = base64,
                left = 0f,
                top = 0f,
                width = maxWidth.toFloat(),
                height = maxHeight.toFloat(),
            )
            controller.addElement(element)
            drawingView.requestRender()
        } catch (e: Exception) {
            // Ignore import errors
        }
    }

    private fun showProjectSettings() {
        val fpsInput = android.widget.EditText(this)
        fpsInput.hint = "FPS (1-60)"
        fpsInput.inputType = android.text.InputType.TYPE_CLASS_NUMBER
        fpsInput.setText(controller.getFps().toInt().toString())
        fpsInput.setTextColor(android.graphics.Color.BLACK)
        fpsInput.setPadding(16, 16, 16, 16)

        val bgButton = android.widget.Button(this)
        bgButton.text = "Background Color"
        bgButton.setTextColor(android.graphics.Color.BLACK)
        bgButton.setPadding(16, 16, 16, 16)

        var currentBg = controller.getBackground()
        bgButton.setOnClickListener {
            val hsv = android.graphics.Color.colorToHSV(currentBg, android.graphics.FloatArray(3))
            val colorDialog = android.app.AlertDialog.Builder(this)
            val view = android.view.LayoutInflater.from(this)
                .inflate(android.R.layout.select_dialog_singlechoice, null, false)
            // Simple color picker: just use a basic dialog with preset colors
            val colors = arrayOf(
                "#FFFFFFFF" to 0xFFFFFFFF,
                "#FFF7F1E3" to 0xFFF7F1E3,
                "#FF1B1B22" to 0xFF1B1B22,
                "#FF2C3E50" to 0xFF2C3E50,
                "#FFFFF3B0" to 0xFFFFF3B0,
                "#FFE8F5E9" to 0xFFE8F5E9,
            )
            val names = colors.map { it.first }
            android.app.AlertDialog.Builder(this)
                .setTitle("Background Color")
                .setItems(names) { _, which ->
                    currentBg = colors[which].second
                    bgButton.setBackgroundColor(currentBg)
                }
                .setPositiveButton("OK", null)
                .show()
        }
        bgButton.setBackgroundColor(currentBg)

        val layout = android.widget.LinearLayout(this)
        layout.orientation = android.widget.LinearLayout.VERTICAL
        layout.addView(fpsInput)
        layout.addView(bgButton)

        android.app.AlertDialog.Builder(this)
            .setTitle("Project Settings")
            .setView(layout)
            .setPositiveButton("Apply") { _, _ ->
                val fps = fpsInput.text.toString().toFloatOrNull() ?: 12f
                controller.setFps(fps)
                controller.setBackground(currentBg)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showFrameActions(index: Int) {
        val options = arrayOf("Duplicate", "Delete", "Hold ×1", "Hold ×2", "Hold ×3")
        AlertDialog.Builder(this)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        controller.duplicateFrame()
                        drawingView.duplicateFrame()
                        rebuildTimeline()
                    }
                    1 -> {
                        controller.deleteFrame()
                        drawingView.deleteFrame()
                        rebuildTimeline()
                    }
                    2 -> controller.setFrameHold(1)
                    3 -> controller.setFrameHold(2)
                    4 -> controller.setFrameHold(3)
                }
            }
            .show()
    }

    private fun showTextDialog() {
        val input = android.widget.EditText(this)
        input.hint = "Enter text"
        input.textSize = 18f
        input.setTextColor(android.graphics.Color.BLACK)
        input.setPadding(16, 16, 16, 16)
        val sizeInput = android.widget.EditText(this)
        sizeInput.hint = "Font size (e.g. 36)"
        sizeInput.inputType = android.text.InputType.TYPE_CLASS_NUMBER
        sizeInput.setText("36")
        sizeInput.textSize = 16f
        sizeInput.setTextColor(android.graphics.Color.BLACK)
        sizeInput.setPadding(16, 16, 16, 16)
        val layout = android.widget.LinearLayout(this)
        layout.orientation = android.widget.LinearLayout.VERTICAL
        layout.addView(input)
        layout.addView(sizeInput)
        AlertDialog.Builder(this)
            .setTitle("Add Text")
            .setView(layout)
            .setPositiveButton("Add") { _, _ ->
                val text = input.text.toString()
                if (text.isNotEmpty()) {
                    val size = sizeInput.text.toString().toFloatOrNull() ?: 36f
                    val project = controller.getProject()
                    controller.addText(
                        project.width.toFloat() / 2f,
                        project.height.toFloat() / 2f,
                        text,
                        size,
                    )
                    drawingView.addText(
                        project.width.toFloat() / 2f,
                        project.height.toFloat() / 2f,
                        text,
                        size,
                    )
                    controller.setTool(0) // switch back to brush
                    drawingView.setTool(0)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun saveProject() {
        job = scope.launch {
            withContext(Dispatchers.Default) {
                store.save(controller.getProject())
            }
        }
    }

    override fun onDestroy() {
        job?.cancel()
        controller.dispose()
        super.onDestroy()
    }
}
