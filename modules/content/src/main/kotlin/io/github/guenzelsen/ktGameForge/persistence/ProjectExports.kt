package io.github.guenzelsen.ktGameForge.persistence

import io.github.guenzelsen.ktGameForge.assets.ModelDependencies
import io.github.guenzelsen.ktGameForge.assets.Project
import io.github.guenzelsen.ktGameForge.assets.ProjectFiles
import io.github.guenzelsen.ktGameForge.document.ComponentReferences
import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.io.AudioFiles
import io.github.guenzelsen.ktGameForge.scene.ObjectFile
import io.github.guenzelsen.ktGameForge.scene.SceneFile
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** Validates and copies a playable project for the installed game distribution. */
object ProjectExports {
    private const val REFERENCE_PREFIX = "asset:"
    private const val LAUNCH_FILE = "game.properties"
    private const val INSTRUCTIONS_FILE = "PLAY.txt"
    private val INSTRUCTIONS =
        """
        Run these in the repository that exported this game, the engine or a game's own (Windows: gradlew.bat).

        Play:                              ./gradlew play -PgameProject=<export folder>
        Open in the editor:                ./gradlew editor -PgameProject=<export folder>
        Package for players without a JDK: ./gradlew packageApp -PgameProject=<export folder>

        Restart returns to the last reached checkpoint and resets puzzle objects.
        """.trimIndent() + "\n"

    /** Lists every missing asset, prefab, object target, or objective target in any level. */
    fun validate(project: Project): List<String> = Validator(project).apply { levels() }.issues.distinct()

    /** The level scenes. */
    private fun scenes(project: Project): List<Path> =
        project.levels
            .map(project::resolve)

    private class Validator(
        val project: Project,
    ) {
        val issues = mutableListOf<String>()
        val visited = mutableSetOf<String>()

        private fun asset(reference: String) {
            if (!reference.startsWith(REFERENCE_PREFIX)) return
            val id = reference.removePrefix(REFERENCE_PREFIX)
            if (!visited.add(id)) return
            val entry = project.assets.firstOrNull { it.id == id }
            if (entry == null) {
                issues += "Missing catalog asset $reference"
                return
            }
            val path = project.resolve(entry.path)
            if (!Files.isRegularFile(path)) {
                issues += "Missing ${entry.type} file ${entry.path}"
                return
            }
            when (entry.type) {
                ProjectFiles.MODEL ->
                    runCatching { ModelDependencies.collect(path) }
                        .onSuccess { dependencies ->
                            dependencies.forEach { dependency ->
                                if (!dependency.startsWith(project.root)) {
                                    issues +=
                                        "Model ${entry.name} has a dependency outside the project: $dependency"
                                } else {
                                    val catalogEntry = project.assets.firstOrNull { project.resolve(it.path) == dependency }
                                    if (catalogEntry != null) {
                                        asset(project.reference(catalogEntry))
                                    } else if (dependency.fileName
                                            .toString()
                                            .substringAfterLast(
                                                '.',
                                                "",
                                            ).lowercase() in setOf("png", "jpg", "jpeg")
                                    ) {
                                        issues += "Model ${entry.name} has an uncataloged texture: $dependency"
                                    }
                                }
                            }
                        }.onFailure { issues += "Model ${entry.name}: ${it.message}" }
                ProjectFiles.AUDIO ->
                    runCatching { AudioFiles.inspect(path) }.onFailure { issues += "Sound ${entry.name}: ${it.message}" }
                ProjectFiles.PREFAB ->
                    runCatching { SceneFiles.read(path) }.onSuccess(::scene).onFailure {
                        issues +=
                            "Prefab ${entry.name}: ${it.message}"
                    }
            }
        }

        /** A sound reference must name an audio asset; bundled sounds ship with the game. */
        private fun sound(reference: String) {
            asset(reference)
            val entry = project.assets.firstOrNull { project.reference(it) == reference } ?: return
            if (entry.type != ProjectFiles.AUDIO) issues += "Sound ${entry.name} is a ${entry.type}, not audio"
        }

        private fun objectRefs(obj: ObjectFile) {
            obj.geometry?.path?.let(::asset)
            obj.texture?.let(::asset)
            obj.components
                .orEmpty()
                .flatMap { listOfNotNull(it.texture, it.normalTexture) }
                .forEach(::asset)
            obj.components.mapNotNull { it.sound }.forEach(::sound)
            obj.prefabLink?.let { link ->
                if (link.asset.startsWith(REFERENCE_PREFIX)) {
                    asset(link.asset)
                } else {
                    issues += "Linked prefab '${obj.name}' must use a project asset ID"
                }
                objectRefs(link.base)
            }
            obj.children.forEach(::objectRefs)
        }

        fun levels() {
            scenes(project).forEach { path ->
                val first = issues.size
                runCatching { SceneFiles.read(path) }.onSuccess(::scene).onFailure { issues += it.message.orEmpty() }
                val name =
                    project.root
                        .relativize(path)
                        .toString()
                        .replace('\\', '/')
                for (index in first until issues.size) issues[index] = "Level $name: ${issues[index]}"
            }
        }

        fun scene(file: SceneFile) {
            issues += ComponentReferences.missing(file)
            file.skybox.orEmpty().forEach(::asset)
            file.settings?.music?.let(::sound)
            file.objects.forEach(::objectRefs)
            val ids = mutableSetOf<String>()

            fun collect(obj: ObjectFile) {
                ids += obj.id
                obj.children.forEach(::collect)
            }
            file.objects.forEach(::collect)
            file.settings
                ?.objectives
                .orEmpty()
                .mapNotNull { it.doorId }
                .filter { it !in ids }
                .forEach { issues += "Objective has missing door $it" }
            file.settings
                ?.objectives
                .orEmpty()
                .mapNotNull { it.checkpointId }
                .filter { it !in ids }
                .forEach { issues += "Objective has missing checkpoint $it" }
        }
    }

    /** Copies the validated project to a new directory and writes game launch instructions. */
    fun export(
        project: Project,
        destination: Path,
    ): Path {
        val validator = Validator(project).apply { levels() }
        val issues = validator.issues.distinct()
        require(issues.isEmpty()) { issues.joinToString("\n") }
        val target = destination.toAbsolutePath().normalize()
        require(!Files.exists(target)) { "Export destination already exists: $target" }
        require(!target.startsWith(project.root)) { "Export destination must be outside the source project" }
        // Saved to the source first, so every export of this project shares one ID and one save file.
        val staging = Files.createTempDirectory(target.parent, ".project-export-")
        try {
            fun copy(source: Path) {
                val relative = project.root.relativize(source)
                val output = staging.resolve(relative.toString())
                Files.createDirectories(output.parent)
                Files.copy(source, output)
            }
            scenes(project).forEach(::copy)
            val included = project.assets.filter { it.id in validator.visited }
            val files = mutableSetOf<Path>()
            included.forEach { entry ->
                val path = project.resolve(entry.path)
                if (entry.type == ProjectFiles.MODEL) files += ModelDependencies.collect(path) else files.add(path)
            }
            files.forEach(::copy)
            ProjectFiles.write(staging, project.file.copy(assets = included))
            Files.writeString(staging.resolve(LAUNCH_FILE), "mode=game\n")
            Files.writeString(staging.resolve(INSTRUCTIONS_FILE), INSTRUCTIONS)
            Files.move(staging, target, StandardCopyOption.ATOMIC_MOVE)
            return target
        } catch (error: Exception) {
            Files.walk(staging).use { it.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists) }
            throw error
        }
    }
}
