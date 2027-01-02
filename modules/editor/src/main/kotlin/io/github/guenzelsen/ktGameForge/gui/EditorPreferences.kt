package io.github.guenzelsen.ktGameForge.gui

import com.google.gson.Gson
import io.github.guenzelsen.ktGameForge.data.Data
import io.github.guenzelsen.ktGameForge.io.AtomicFiles
import org.joml.Vector3f
import java.nio.file.Files
import java.nio.file.Path

/** User-specific editor state stored separately from scenes and projects. */
class EditorPreferences(
    private val directory: Path = Path.of(System.getProperty("user.home"), ".kt-game-forge"),
) {
    private companion object {
        const val RECENT_PROJECTS = 10
    }

    /**
     * Camera pose and project list saved outside scene files.
     *
     * @property projects absolute project folders, the most recently opened first.
     */
    data class Data(
        val cameraPosition: List<Float> = listOf(0f, 5f, 12f),
        val cameraRotation: List<Float> = listOf(15f, 0f, 0f),
        val projects: List<String> = emptyList(),
    )

    private val gson = Gson()
    private val document get() = directory.resolve("editor.json")
    val layoutPath: Path get() = directory.resolve("layout.ini")

    /** Where the game keeps one save file per project. */
    val savesDirectory: Path get() = directory.resolve("saves")

    /** The player's settings. */
    val settingsPath: Path get() = directory.resolve("settings.json")
    val untitledScenePath: Path get() = directory.resolve("untitled.scene.json")

    /** Where the output of games started from the project overview goes. */
    val logsDirectory: Path get() = directory.resolve("logs")
    var data: Data = read() ?: Data()
        private set

    /** The projects offered for quick switching. */
    val recentProjects: List<String> get() = data.projects.take(RECENT_PROJECTS)

    /** Saves the editor camera. */
    fun save(
        cameraPosition: Vector3f,
        cameraRotation: Vector3f,
    ) = update {
        it.copy(
            cameraPosition = listOf(cameraPosition.x, cameraPosition.y, cameraPosition.z),
            cameraRotation = listOf(cameraRotation.x, cameraRotation.y, cameraRotation.z),
        )
    }

    /** Puts an opened project at the top of the list. */
    fun openedProject(path: Path) {
        val project = entry(path)
        update { it.copy(projects = listOf(project) + (it.projects - project)) }
    }

    /** Adds projects that are not listed yet to the end of the list. */
    fun addProjects(paths: List<Path>) = update { it.copy(projects = (it.projects + paths.map(::entry)).distinct()) }

    /** Takes a project off the list; its files stay. */
    fun removeProject(path: Path) = update { it.copy(projects = it.projects - entry(path)) }

    private fun entry(path: Path) = path.toAbsolutePath().normalize().toString()

    private fun read(): Data? = runCatching { gson.fromJson(Files.readString(document), Data::class.java) }.getOrNull()

    /** Changes the file's current state, since another running editor may have written it in the meantime. */
    private fun update(change: (Data) -> Data) {
        data = change(read() ?: data)
        Files.createDirectories(directory)
        AtomicFiles.write(document, gson.toJson(data))
    }
}
