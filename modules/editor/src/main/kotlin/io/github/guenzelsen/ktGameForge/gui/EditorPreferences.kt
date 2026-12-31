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
    /** Camera pose and recent project list saved outside scene files. */
    data class Data(
        val cameraPosition: List<Float> = listOf(0f, 5f, 12f),
        val cameraRotation: List<Float> = listOf(15f, 0f, 0f),
        val recentProjects: List<String> = emptyList(),
    )

    private val gson = Gson()
    private val document get() = directory.resolve("editor.json")
    val layoutPath: Path get() = directory.resolve("layout.ini")

    /** Where the game keeps one save file per project. */
    val savesDirectory: Path get() = directory.resolve("saves")

    /** The player's settings. */
    val settingsPath: Path get() = directory.resolve("settings.json")
    val untitledScenePath: Path get() = directory.resolve("untitled.scene.json")
    var data: Data = runCatching { gson.fromJson(Files.readString(document), Data::class.java) }.getOrNull() ?: Data()
        private set

    /** Saves camera and recent-project changes. */
    fun save(
        cameraPosition: Vector3f,
        cameraRotation: Vector3f,
    ) {
        data =
            data.copy(
                cameraPosition = listOf(cameraPosition.x, cameraPosition.y, cameraPosition.z),
                cameraRotation = listOf(cameraRotation.x, cameraRotation.y, cameraRotation.z),
            )
        Files.createDirectories(directory)
        AtomicFiles.write(document, gson.toJson(data))
    }

    /** Records a project opening, keeping a short list for the picker. */
    fun openedProject(path: Path) {
        val normalized = path.toAbsolutePath().normalize().toString()
        data = data.copy(recentProjects = (listOf(normalized) + data.recentProjects.filter { it != normalized }).take(10))
    }
}
