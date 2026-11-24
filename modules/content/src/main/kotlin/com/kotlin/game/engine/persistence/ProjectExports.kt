package com.kotlin.game.engine.persistence

import com.kotlin.game.engine.assets.ModelDependencies
import com.kotlin.game.engine.assets.Project
import com.kotlin.game.engine.assets.ProjectFiles
import com.kotlin.game.engine.document.ComponentReferences
import com.kotlin.game.engine.document.SceneFiles
import com.kotlin.game.engine.scene.ObjectFile
import com.kotlin.game.engine.scene.SceneFile
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** Validates and copies a playable project for the installed game distribution. */
object ProjectExports {
    private const val REFERENCE_PREFIX = "asset:"
    private const val LAUNCH_FILE = "game.properties"
    private const val INSTRUCTIONS_FILE = "PLAY.txt"

    /** Lists every missing asset, prefab, object target, or objective target. */
    fun validate(project: Project): List<String> {
        val startup =
            runCatching { SceneFiles.read(project.startupScene) }.getOrElse {
                return listOf("Startup scene: ${it.message}")
            }
        return Validator(project).apply { scene(startup) }.issues.distinct()
    }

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
                ProjectFiles.PREFAB ->
                    runCatching { SceneFiles.read(path) }.onSuccess(::scene).onFailure {
                        issues +=
                            "Prefab ${entry.name}: ${it.message}"
                    }
            }
        }

        private fun objectRefs(obj: ObjectFile) {
            obj.geometry?.path?.let(::asset)
            obj.texture?.let(::asset)
            obj.components
                .orEmpty()
                .flatMap { listOfNotNull(it.texture, it.normalTexture) }
                .forEach(::asset)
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

        fun scene(file: SceneFile) {
            issues += ComponentReferences.missing(file)
            file.skybox.orEmpty().forEach(::asset)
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
        val startup = SceneFiles.read(project.startupScene)
        val validator = Validator(project).apply { scene(startup) }
        val issues = validator.issues.distinct()
        require(issues.isEmpty()) { issues.joinToString("\n") }
        val target = destination.toAbsolutePath().normalize()
        require(!Files.exists(target)) { "Export destination already exists: $target" }
        require(!target.startsWith(project.root)) { "Export destination must be outside the source project" }
        val staging = Files.createTempDirectory(target.parent, ".project-export-")
        try {
            fun copy(source: Path) {
                val relative = project.root.relativize(source)
                val output = staging.resolve(relative.toString())
                Files.createDirectories(output.parent)
                Files.copy(source, output)
            }
            copy(project.startupScene)
            val included = project.assets.filter { it.id in validator.visited }
            val files = mutableSetOf<Path>()
            included.forEach { entry ->
                val path = project.resolve(entry.path)
                if (entry.type == ProjectFiles.MODEL) files += ModelDependencies.collect(path) else files.add(path)
            }
            files.forEach(::copy)
            ProjectFiles.write(Project(staging, project.file.copy(assets = included)))
            Files.writeString(staging.resolve(LAUNCH_FILE), "mode=game\n")
            Files.writeString(
                staging.resolve(INSTRUCTIONS_FILE),
                "Open in the installed editor: bin/kotlin-graphic-engine --editor --project=<export folder>\n" +
                    "Play with the installed game: bin/kotlin-graphic-engine --game --project=<export folder>\n" +
                    "Restart returns to the last reached checkpoint and resets puzzle objects.\n",
            )
            Files.move(staging, target, StandardCopyOption.ATOMIC_MOVE)
            return target
        } catch (error: Exception) {
            Files.walk(staging).use { it.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists) }
            throw error
        }
    }
}
