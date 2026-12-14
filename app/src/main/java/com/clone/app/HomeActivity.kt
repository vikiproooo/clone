package com.clone.app

import android.app.AlertDialog
import android.content.DialogInterface
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.clone.app.storage.ProjectStore
import com.clone.app.storage.ProjectSummary
import com.clone.app.storage.summary
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HomeActivity : AppCompatActivity() {
    private lateinit var store: ProjectStore
    private lateinit var adapter: ProjectsAdapter
    private val scope = CoroutineScope(Dispatchers.Main)
    private var job: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)

        store = ProjectStore(this)

        adapter = ProjectsAdapter(
            onOpen = { projectId ->
                val intent = Intent(this@HomeActivity, EditorActivity::class.java)
                intent.putExtra("projectId", projectId)
                startActivity(intent)
            },
            onRename = { projectId, newName ->
                val project = store.loadAll().firstOrNull { it.id == projectId }
                project?.let {
                    it.name = newName
                    runSave { store.save(it) }
                }
            },
            onDuplicate = { projectId ->
                val project = store.loadAll().firstOrNull { it.id == projectId }
                project?.let { runSave { store.save(it.duplicate()) } }
            },
            onDelete = { projectId ->
                val project = store.loadAll().firstOrNull { it.id == projectId }
                project?.let { runSave { store.delete(project.id) } }
            },
        )

        val list = findViewById<RecyclerView>(R.id.projectsList)
        list.layoutManager = GridLayoutManager(this, 2)
        list.adapter = adapter

        findViewById<ExtendedFloatingActionButton>(R.id.newProjectFab).setOnClickListener {
            showNewProjectDialog()
        }

        loadProjects()
    }

    override fun onDestroy() {
        job?.cancel()
        super.onDestroy()
    }

    private fun loadProjects() {
        job = scope.launch {
            val projects = withContext(Dispatchers.Default) { store.loadAll() }
            adapter.submitList(projects.map { it.summary() })
            findViewById<View>(R.id.emptyState).visibility =
                if (projects.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    private fun runSave(block: () -> Unit) {
        job = scope.launch {
            withContext(Dispatchers.Default) { block() }
            loadProjects()
        }
    }

    private fun showNewProjectDialog() {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_new_project, null)
        val nameField = view.findViewById<EditText>(R.id.projectName)
        val fpsField = view.findViewById<EditText>(R.id.projectFps)
        nameField.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {}
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val text = s?.toString() ?: ""
                fpsField.setText(if (text.isNotEmpty()) "12" else "")
            }
        })
        AlertDialog.Builder(this)
            .setTitle("New Project")
            .setView(view)
            .setPositiveButton("Create") { _, _ ->
                val name = nameField.text.toString().trim().ifEmpty { "Untitled" }
                val fps = fpsField.text.toString().toFloatOrNull() ?: 12f
                runSave {
                    val project = com.clone.app.model.AnimationProject.empty(
                        name = name,
                        width = 1920,
                        height = 1080,
                        fps = fps,
                    )
                    store.save(project)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}

class ProjectsAdapter(
    private val onOpen: (String) -> Unit,
    private val onRename: (String, String) -> Unit,
    private val onDuplicate: (String) -> Unit,
    private val onDelete: (String) -> Unit,
) : RecyclerView.Adapter<ProjectsAdapter.ViewHolder>() {

    private var items: List<ProjectSummary> = emptyList()

    fun submitList(items: List<ProjectSummary>) {
        this.items = items
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_project, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val preview: View = itemView.findViewById(R.id.preview)
        private val nameView: TextView = itemView.findViewById(R.id.name)
        private val metaView: TextView = itemView.findViewById(R.id.meta)
        private val menuButton: ImageButton = itemView.findViewById(R.id.menu)
        private var currentId: String = ""

        fun bind(summary: ProjectSummary) {
            currentId = summary.id
            nameView.text = summary.name
            metaView.text = "${summary.frameCount} frames · ${summary.canvasLabel} · ${summary.fps.toInt()} fps"
            itemView.setOnClickListener { onOpen(currentId) }

            menuButton.setOnClickListener {
                val options = arrayOf("Rename", "Duplicate", "Delete")
                AlertDialog.Builder(itemView.context)
                    .setItems(options) { _, which ->
                        when (which) {
                            0 -> renameDialog()
                            1 -> onDuplicate(currentId)
                            2 -> deleteDialog()
                        }
                    }
                    .show()
            }
        }

        private fun renameDialog() {
            val field = EditText(itemView.context).apply {
                setText(nameView.text)
                setSelection(text.length)
            }
            AlertDialog.Builder(itemView.context)
                .setTitle("Rename")
                .setView(field)
                .setPositiveButton("Save") { _, _ ->
                    val newName = field.text.toString().trim()
                    if (newName.isNotEmpty()) onRename(currentId, newName)
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        private fun deleteDialog() {
            AlertDialog.Builder(itemView.context)
                .setTitle("Delete project?")
                .setMessage("This will permanently delete the project.")
                .setPositiveButton("Delete") { _, _ -> onDelete(currentId) }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }
}
