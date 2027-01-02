package io.github.guenzelsen.ktGameForge.gui

import io.github.guenzelsen.ktGameForge.assets.GameRepository
import io.github.guenzelsen.ktGameForge.assets.ProjectFiles
import java.nio.file.Files
import java.nio.file.Path

/**
 * One row of the project overview.
 *
 * @property repository the Gradle build with the game's own code, or null for a project without code.
 * @property problem why the project cannot be opened, or null when it can.
 */
data class ProjectSummary(
    val root: Path,
    val title: String,
    val repository: GameRepository?,
    val problem: String?,
) {
    companion object {
        /** Reads the project in [root]; a missing or unreadable one becomes a row with a problem. */
        fun of(root: Path): ProjectSummary {
            val name = root.fileName?.toString() ?: root.toString()
            if (!Files.isDirectory(root)) return ProjectSummary(root, name, null, "The folder is missing")
            return try {
                ProjectSummary(root, ProjectFiles.open(root).title, GameRepository.of(root), null)
            } catch (error: IllegalArgumentException) {
                ProjectSummary(root, name, null, error.message ?: "The project cannot be read")
            }
        }
    }
}
