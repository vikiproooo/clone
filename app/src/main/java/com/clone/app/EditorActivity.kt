package com.clone.app

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import com.clone.app.model.AnimationProject
import com.clone.app.storage.ProjectStore
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class EditorActivity : AppCompatActivity() {
    private lateinit var drawingView: DrawingView
    private lateinit var store: ProjectStore
    private var project: AnimationProject = AnimationProject.empty("Untitled")
    private var job: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main)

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
                    project = loaded
                    runOnUiThread {
                        initEditor()
                    }
                } else {
                    finish()
                }
            }
        } else {
            initEditor()
        }

        findViewById<Button>(R.id.backButton).setOnClickListener { finish() }
        findViewById<Button>(R.id.undoButton).setOnClickListener { drawingView.undo() }
        findViewById<Button>(R.id.redoButton).setOnClickListener { drawingView.redo() }
        findViewById<Button>(R.id.playButton).setOnClickListener { drawingView.togglePlayback() }
        findViewById<Button>(R.id.addFrameButton).setOnClickListener { drawingView.addFrame() }

        setupTools()
    }

    private fun initEditor() {
        drawingView = findViewById(R.id.drawingView)
        drawingView.setProject(project)
        title = project.name
    }

    override fun onDestroy() {
        job?.cancel()
        super.onDestroy()
    }

    private fun setupTools() {
        val tools = listOf("Brush", "Eraser", "Fill", "Shapes", "Text", "Lasso", "Pick", "Move")
        val row = findViewById<LinearLayout>(R.id.toolRow)
        tools.forEachIndexed { index, name ->
            val button = Button(this).apply {
                text = name
                setTextColor(
                    getColor(
                        if (index == 0) R.color.accent else R.color.text_muted,
                    ),
                )
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                minWidth = 0
                minimumWidth = 0
                setPadding(20, 0, 20, 0)
                textSize = 12f
                setOnClickListener {
                    drawingView.setTool(index)
                    for (i in 0 until row.childCount) {
                        (row.getChildAt(i) as Button).setTextColor(
                            getColor(if (i == index) R.color.accent else R.color.text_muted),
                        )
                    }
                }
            }
            row.addView(button)
        }
    }

    override fun onResume() {
        super.onResume()
        drawingView.onResume()
    }

    override fun onPause() {
        drawingView.onPause()
        super.onPause()
    }
}
