package com.clone.app.storage

import android.content.Context
import com.clone.app.model.AnimationProject
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import kotlin.collections.sortedByDescending
import org.json.JSONObject

/** Persists animation projects as JSON files in the app's internal files dir. */
class ProjectStore(private val context: Context) {
    private val dir = File(context.filesDir, "projects").apply { mkdirs() }

    /** Returns all projects, newest first (blocking IO). */
    fun loadAll(): List<AnimationProject> {
        val files = dir.listFiles { f -> f.isFile && f.extension == "json" }
            ?.toList() ?: emptyList<File>()
        return files.sortedByDescending { it.lastModified() }.mapNotNull { file ->
            try {
                AnimationProject.fromJson(
                    JSONObject(java.nio.file.Files.readString(file.toPath())),
                )
            } catch (_: Exception) {
                null
            }
        }
    }

    /** Saves a project (blocking IO). Call off the main thread. */
    fun save(project: AnimationProject) {
        project.updatedAt = System.currentTimeMillis()
        val file = File(dir, "${project.id}.json")
        val bytes = project.toJson().toString(2).toByteArray()
        val output = FileOutputStream(file)
        output.write(bytes)
        output.close()
    }

    fun delete(id: String) {
        File(dir, "$id.json").delete()
    }
}

/** A compact summary used by the home screen gallery. */
data class ProjectSummary(
    val id: String,
    val name: String,
    val frameCount: Int,
    val canvasLabel: String,
    val fps: Float,
    val updatedAt: Long,
)

fun AnimationProject.summary(): ProjectSummary =
    ProjectSummary(
        id = id,
        name = name,
        frameCount = frames.size,
        canvasLabel = "$width × $height",
        fps = fps,
        updatedAt = updatedAt,
    )
