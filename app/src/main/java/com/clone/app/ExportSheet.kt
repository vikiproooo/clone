package com.clone.app

import android.app.Dialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Bitmap.CompressFormat.PNG
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.ProgressBar
import android.widget.TextView
import com.clone.app.state.EditorController
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ExportSheet private constructor(
    private val context: Context,
    private val controller: EditorController,
    private val drawingView: DrawingView,
) : Dialog(context, R.style.Theme_Clone_DialogBottomSheet) {

    private var exportAll = true
    private var exportGif = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.sheet_export)

        val project = controller.getProject()
        val frameCount = project.frames.size

        findViewById<TextView>(R.id.exportFrameCount).text = "$frameCount frames"

        val allCheck = findViewById<CheckBox>(R.id.exportAllCheck)
        val gifCheck = findViewById<CheckBox>(R.id.exportGifCheck)
        allCheck.isChecked = true
        gifCheck.isChecked = false

        allCheck.setOnCheckedChangeListener { _, checked -> exportAll = checked }
        gifCheck.setOnCheckedChangeListener { _, checked -> exportGif = checked }

        findViewById<Button>(R.id.exportCancel).setOnClickListener { dismiss() }

        findViewById<Button>(R.id.exportSave).setOnClickListener {
            val progressBar = findViewById<ProgressBar>(R.id.exportProgress)
            val statusText = findViewById<TextView>(R.id.exportStatus)
            progressBar.visibility = View.VISIBLE
            statusText.text = "Exporting..."

            val exportDir = File(
                context.getExternalFilesDir(null) ?: context.filesDir,
                "Clone",
            )
            exportDir.mkdirs()

            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val framesToExport = if (exportAll) project.frames.indices.toList() else listOf(controller.getFrameIndex())

            var count = 0
            for (i in framesToExport) {
                val bitmap = drawingView.renderFrame(i)
                val file = File(exportDir, "clone_${timestamp}_frame_${i}.png")
                try {
                    FileOutputStream(file).use { out ->
                        bitmap.compress(PNG, 100, out)
                    }
                    count++
                    statusText.text = "Exported $count/${framesToExport.size} frames"
                } catch (e: Exception) {
                    statusText.text = "Error: ${e.message}"
                }
                bitmap.recycle()
            }

            progressBar.visibility = View.GONE
            statusText.text = "Saved $count files to $exportDir"
        }
    }

    companion object {
        fun show(context: Context, controller: EditorController, drawingView: DrawingView) {
            ExportSheet(context, controller, drawingView).show()
        }
    }
}
