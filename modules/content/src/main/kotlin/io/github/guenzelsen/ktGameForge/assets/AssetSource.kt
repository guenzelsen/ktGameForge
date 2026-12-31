package io.github.guenzelsen.ktGameForge.assets

import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshData
import io.github.guenzelsen.ktGameForge.io.ImportSettings
import io.github.guenzelsen.ktGameForge.io.ModelLoader
import io.github.guenzelsen.ktGameForge.io.ModelScene
import java.nio.file.Files
import java.nio.file.Path

/** Resolves bundled paths or portable project IDs and imports CPU model data. */
class AssetSource : AutoCloseable {
    var project: Project? = null
    private val extracted = Files.createTempDirectory("kotlin-engine-assets-")

    fun key(reference: String): String =
        if (reference.startsWith("asset:")) {
            val active = requireNotNull(project) { "Open a project to resolve '$reference'" }
            "${active.root}:$reference"
        } else {
            reference
        }

    fun file(reference: String): Path =
        if (reference.startsWith("asset:")) {
            val active = requireNotNull(project) { "Open a project to resolve '$reference'" }
            val asset = active.asset(reference.removePrefix("asset:"))
            val resolved = active.resolve(asset.path)
            require(Files.isRegularFile(resolved)) { "Missing project asset '${asset.name}' at ${asset.path}" }
            resolved
        } else {
            extract(reference)
        }

    fun model(reference: String): List<MeshData> = scene(reference).meshes

    /** Imports a model with its node hierarchy, applying the import options recorded in the catalog. */
    fun scene(reference: String): ModelScene {
        val path = file(reference)
        if (reference.startsWith("asset:")) {
            val root = requireNotNull(project).root
            require(ModelDependencies.collect(path).all { it.startsWith(root) }) { "Model dependency escapes project folder: $reference" }
        } else if (reference.endsWith(".obj", true)) {
            Files.readAllLines(path).filter { it.trim().startsWith("mtllib ") }.forEach { line ->
                extract(relativeAsset(reference, line.trim().substringAfter("mtllib ").trim()))
            }
        }
        val settings =
            if (reference.startsWith("asset:")) {
                ModelImportOptions.from(requireNotNull(project).asset(reference.removePrefix("asset:")).settings).settings
            } else {
                ImportSettings()
            }
        return ModelLoader.loadScene(path.toString(), settings)
    }

    fun importedTexture(
        modelReference: String,
        textureReference: String,
    ): String =
        if (modelReference.startsWith("asset:")) {
            val active = requireNotNull(project)
            val model = active.asset(modelReference.removePrefix("asset:"))
            val relative =
                (
                    Path
                        .of(
                            model.path,
                        ).parent ?: Path.of("")
                ).resolve(textureReference.replace('\\', '/')).normalize().toString().replace('\\', '/')
            active.referenceForPath(relative) ?: throw IllegalArgumentException("Missing catalog entry for model texture '$relative'")
        } else {
            relativeAsset(modelReference, textureReference)
        }

    private fun relativeAsset(
        base: String,
        reference: String,
    ): String {
        val path =
            (Path.of(base).parent ?: Path.of(""))
                .resolve(reference.replace('\\', '/'))
                .normalize()
                .toString()
                .replace('\\', '/')
        return SceneFiles.assetPath(path)
    }

    private fun extract(path: String): Path {
        SceneFiles.assetPath(path)
        val target = extracted.resolve(path)
        if (Files.exists(target)) return target
        val stream = javaClass.getResourceAsStream("/$path") ?: throw IllegalArgumentException("Missing asset '$path'")
        Files.createDirectories(target.parent)
        stream.use { Files.copy(it, target) }
        return target
    }

    override fun close() {
        Files.walk(extracted).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists) }
    }
}
