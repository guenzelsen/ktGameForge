package io.github.guenzelsen.ktGameForge.assets

import java.nio.file.Files
import java.nio.file.Path

/**
 * The Gradle build of a game with its own code, whose editor and game must be started through its wrapper.
 *
 * @property root the folder of the Gradle project that uses the engine's plugin, which may be a subproject.
 * @property wrapper the Gradle wrapper script for this operating system, in [root] or above it.
 */
data class GameRepository(
    val root: Path,
    val wrapper: Path,
) {
    companion object {
        /** The folder of a game repository that holds its project, unless the build script changes it. */
        const val PROJECT_DIRECTORY = "game"
        private const val PLUGIN_ID = "io.github.guenzelsen.kt-game-forge"
        private const val BUILD_SCRIPT = "build.gradle.kts"
        private val WRAPPER = if (System.getProperty("os.name").startsWith("Windows")) "gradlew.bat" else "gradlew"

        /**
         * The repository that the project in [projectRoot] belongs to, or null for a project without code. The build script
         * must be directly above the project, because the engine's own build is further up from its samples.
         */
        fun of(projectRoot: Path): GameRepository? {
            val root = projectRoot.toAbsolutePath().normalize().parent ?: return null
            val usesPlugin = runCatching { PLUGIN_ID in Files.readString(root.resolve(BUILD_SCRIPT)) }.getOrDefault(false)
            if (!usesPlugin) return null
            val wrapper = generateSequence(root) { it.parent }.map { it.resolve(WRAPPER) }.firstOrNull(Files::isRegularFile)
            return wrapper?.let { GameRepository(root, it) }
        }
    }
}
