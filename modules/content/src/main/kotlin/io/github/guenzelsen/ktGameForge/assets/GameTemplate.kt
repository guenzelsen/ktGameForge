package io.github.guenzelsen.ktGameForge.assets

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.COPY_ATTRIBUTES
import kotlin.io.path.invariantSeparatorsPathString

/** Writes the Gradle build and entry point of a new game with its own code. */
object GameTemplate {
    private const val NAME = "@NAME@"
    private const val TITLE = "@TITLE@"
    private const val ENGINE = "@ENGINE@"
    private const val LAST_ASCII = '\u007e'
    private const val CHECKOUT_PROBE = "build-logic/settings.gradle.kts"

    /** Template resource to the file it becomes. */
    private val FILES =
        mapOf(
            "settings.gradle.kts.template" to "settings.gradle.kts",
            "build.gradle.kts.template" to "build.gradle.kts",
            "gradle.properties.template" to "gradle.properties",
            "gitignore.template" to ".gitignore",
            "README.md.template" to "README.md",
            "Main.kt.template" to "src/main/kotlin/Main.kt",
        )

    /** Copied from the engine, so a new game starts with the same Gradle version. */
    private val WRAPPER_FILES =
        listOf("gradlew", "gradlew.bat", "gradle/wrapper/gradle-wrapper.jar", "gradle/wrapper/gradle-wrapper.properties")

    /** Whether [folder] holds the engine's sources and Gradle plugin, which a game includes in its build. */
    fun isEngineCheckout(folder: Path): Boolean = Files.isRegularFile(folder.resolve(CHECKOUT_PROBE))

    /**
     * Writes the build into the existing folder [root].
     *
     * @param name names the jar, the packaged app and the launcher.
     * @param engine the engine checkout that the game builds against.
     */
    fun write(
        root: Path,
        name: String,
        title: String,
        engine: Path,
    ) {
        require(isEngineCheckout(engine)) { "No engine checkout at $engine" }
        val values = mapOf(NAME to name, TITLE to title, ENGINE to escaped(engineReference(root, engine)))
        FILES.forEach { (resource, file) -> TemplateFiles.write(resource, root.resolve(file), values) }
        WRAPPER_FILES.forEach { file ->
            val target = root.resolve(file)
            Files.createDirectories(target.parent)
            Files.copy(engine.resolve(file), target, COPY_ATTRIBUTES)
        }
    }

    /** Relative, so the game and the engine can be moved together; absolute if they are on different drives. */
    private fun engineReference(
        root: Path,
        engine: Path,
    ): String {
        val target = engine.toRealPath()
        val reference = runCatching { root.toRealPath().relativize(target) }.getOrDefault(target)
        return reference.invariantSeparatorsPathString
    }

    /** Properties files are read as Latin-1, so other characters need an escape. */
    private fun escaped(value: String) = value.map { if (it > LAST_ASCII) "\\u%04x".format(it.code) else it.toString() }.joinToString("")
}
