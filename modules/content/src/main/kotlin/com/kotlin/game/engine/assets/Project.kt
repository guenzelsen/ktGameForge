package com.kotlin.game.engine.assets

import com.kotlin.game.engine.document.SceneFiles
import com.kotlin.game.engine.io.ModelLoader
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

/** Mutable project catalog; IDs stay stable when display names change. */
class Project(val root: Path, internal var file: ProjectFile) {
    val startupScene: Path get() = resolve(file.startupScene)
    val assets: List<ProjectAsset> get() = file.assets

    /** Resolves a catalog entry by stable ID. */
    fun asset(id: String): ProjectAsset = assets.firstOrNull { it.id == id }
        ?: throw IllegalArgumentException("Missing project asset '$id'")

    /** Resolves a path relative to this project root. */
    fun resolve(path: String): Path {
        SceneFiles.assetPath(path)
        val resolved = root.resolve(path).normalize()
        require(resolved.startsWith(root)) { "Asset path escapes project: $path" }
        return resolved
    }

    /** Produces the scene reference for a catalog entry. */
    fun reference(asset: ProjectAsset): String = "asset:${asset.id}"

    /** Returns the catalog reference for a dependency stored at a relative path. */
    fun referenceForPath(path: String): String? = assets.firstOrNull { it.path == path }?.let(::reference)

    /** Changes the displayed name while preserving file paths and scene references. */
    fun rename(id: String, name: String) {
        require(name.isNotBlank()) { "Asset name is empty" }
        asset(id)
        file = file.copy(assets = assets.map { if (it.id == id) it.copy(name = name.trim()) else it })
        save()
    }

    /** Replaces import metadata for an existing asset. */
    fun replace(asset: ProjectAsset) {
        require(assets.any { it.id == asset.id }) { "Missing project asset '${asset.id}'" }
        file = file.copy(assets = assets.map { if (it.id == asset.id) asset else it })
        save()
    }

    /** Adds catalog records after copying their project files. */
    fun add(newAssets: List<ProjectAsset>) {
        val updated = file.copy(assets = assets + newAssets)
        ProjectFiles.validate(updated)
        file = updated
        save()
    }

    /** Persists the project document. */
    fun save() = ProjectFiles.write(this)

    /** Registers a prefab document already located inside the project assets directory. */
    fun registerPrefab(path: Path): ProjectAsset {
        val relative = root.relativize(path.toAbsolutePath().normalize()).toString().replace('\\', '/')
        require(relative.startsWith("${ProjectFiles.ASSETS_DIRECTORY}/")) { "Prefabs must be saved under project assets/" }
        val existing = assets.firstOrNull { it.path == relative }
        require(existing == null || existing.type == ProjectFiles.PREFAB) { "Path belongs to a different asset type" }
        return existing ?: ProjectAsset(
            UUID.randomUUID().toString(), path.fileName.toString(), ProjectFiles.PREFAB, relative
        ).also { add(listOf(it)) }
    }

    /** Copies an OBJ, its MTL files, and their diffuse textures into this project. */
    fun importModel(source: Path): ProjectAsset {
        require(source.fileName.toString().endsWith(".obj", true)) { "Choose an OBJ file" }
        val files = ModelDependencies.collect(source)
        val meshes = ModelLoader.loadModel(source.toAbsolutePath().normalize().toString())
        require(meshes.isNotEmpty()) { "Model contains no meshes" }
        require(meshes.size == 1 || meshes.all { it.name.isNotBlank() }) { "Model has unnamed meshes; references would be ambiguous" }
        val meshNames = meshes.map { it.name.ifBlank { "mesh" } }
        require(meshNames.distinct().size == meshNames.size) { "Model has duplicate mesh names: $meshNames" }
        val id = UUID.randomUUID().toString()
        val folder = "${ProjectFiles.ASSETS_DIRECTORY}/$id"
        var commonRoot = source.toAbsolutePath().normalize().parent
        for (dependency in files) {
            while (!dependency.startsWith(commonRoot)) commonRoot = commonRoot.parent
        }
        val copies = files.map { original ->
            val relative = commonRoot.relativize(original)
            original to "$folder/${relative.toString().replace('\\', '/')}"
        }
        copies.forEach { (original, destination) ->
            val target = resolve(destination)
            require(!Files.exists(target)) { "Filename conflict: $destination" }
            Files.createDirectories(target.parent)
            Files.copy(original, target)
        }
        val modelPath = copies.first { it.first == source.toAbsolutePath().normalize() }.second
        val model = ProjectAsset(id, source.fileName.toString().substringBeforeLast('.'), ProjectFiles.MODEL, modelPath,
            settings = mapOf("format" to "obj", "triangulate" to "true", "generateNormals" to "true"), meshNames = meshNames)
        val textures = copies.filter { (_, target) -> target.endsWith(".png", true) || target.endsWith(".jpg", true) || target.endsWith(".jpeg", true) }
            .map { (_, target) -> ProjectAsset(UUID.randomUUID().toString(), Path.of(target).fileName.toString(), ProjectFiles.TEXTURE, target) }
        add(listOf(model) + textures)
        return model
    }

    /** Copies an image into the catalog. */
    fun importTexture(source: Path): ProjectAsset {
        require(source.fileName.toString().let { it.endsWith(".png", true) || it.endsWith(".jpg", true) || it.endsWith(".jpeg", true) }) { "Choose a PNG or JPEG file" }
        require(Files.isRegularFile(source)) { "Missing texture '$source'" }
        val id = UUID.randomUUID().toString()
        val path = "${ProjectFiles.ASSETS_DIRECTORY}/$id/${source.fileName}"
        val target = resolve(path)
        Files.createDirectories(target.parent)
        Files.copy(source, target)
        return ProjectAsset(id, source.fileName.toString(), ProjectFiles.TEXTURE, path).also { add(listOf(it)) }
    }
}
