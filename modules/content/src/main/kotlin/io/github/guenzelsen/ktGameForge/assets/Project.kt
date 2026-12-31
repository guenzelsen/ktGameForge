package io.github.guenzelsen.ktGameForge.assets

import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.io.AudioFiles
import io.github.guenzelsen.ktGameForge.io.ModelLoader
import io.github.guenzelsen.ktGameForge.io.ModelScene
import java.nio.file.Files
import java.nio.file.Path
import kotlin.uuid.Uuid

/** Mutable project catalog; IDs stay stable when display names change. */
class Project(
    val root: Path,
    internal var file: ProjectFile,
) {
    val startupScene: Path get() = resolve(levels.first())
    val assets: List<ProjectAsset> get() = file.assets
    val id: String get() = file.id
    val title: String get() = file.title.ifBlank { root.fileName.toString() }

    /** The scenes the game plays in order, as project-relative paths. Never empty. */
    val levels: List<String> get() = file.levels

    val gamepad: Boolean get() = file.gamepad

    /** Resolves a catalog entry by stable ID. */
    fun asset(id: String): ProjectAsset =
        assets.firstOrNull { it.id == id }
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
    fun rename(
        id: String,
        name: String,
    ) {
        require(name.isNotBlank()) { "Asset name is empty" }
        asset(id)
        update(file.copy(assets = assets.map { if (it.id == id) it.copy(name = name.trim()) else it }))
    }

    /** Replaces import metadata for an existing asset. */
    fun replace(asset: ProjectAsset) {
        require(assets.any { it.id == asset.id }) { "Missing project asset '${asset.id}'" }
        update(file.copy(assets = assets.map { if (it.id == asset.id) asset else it }))
    }

    /** Adds catalog records after copying their project files. */
    fun add(newAssets: List<ProjectAsset>) = update(file.copy(assets = assets + newAssets))

    /** Persists the project document. */
    fun save() = ProjectFiles.write(root, file)

    /** Turns gamepad input of the game on or off. */
    fun enableGamepad(enabled: Boolean) = update(file.copy(gamepad = enabled))

    /** Sets the title shown by the game; blank falls back to the folder name. */
    fun retitle(title: String) = update(file.copy(title = title.trim()))

    /**
     * Replaces the level order. The first level also becomes the scene the editor opens, so a new first level must be a
     * readable scene, as must every added one. Other listed levels are not checked, so broken ones can be removed.
     */
    fun reorderLevels(levels: List<String>) {
        require(levels.isNotEmpty()) { "A project needs at least one level" }
        val added = levels - file.levels.toSet()
        val newFirst = levels.take(1) - file.levels.first()
        (added + newFirst).distinct().forEach(::requireScene)
        update(file.copy(levels = levels))
    }

    private fun requireScene(level: String) {
        val path = resolve(level)
        require(Files.isRegularFile(path)) { "Missing level scene '$level'" }
        try {
            SceneFiles.read(path)
        } catch (error: IllegalArgumentException) {
            throw IllegalArgumentException("Level '$level' is not a valid scene: ${error.message}", error)
        }
    }

    /** Writes first, so a change that cannot be saved is not kept in memory either. */
    private fun update(changed: ProjectFile) {
        ProjectFiles.write(root, changed)
        file = changed
    }

    /** Registers a prefab document already located inside the project assets directory. */
    fun registerPrefab(path: Path): ProjectAsset {
        val relative = root.relativize(path.toAbsolutePath().normalize()).toString().replace('\\', '/')
        require(relative.startsWith("${ProjectFiles.ASSETS_DIRECTORY}/")) { "Prefabs must be saved under project assets/" }
        val existing = assets.firstOrNull { it.path == relative }
        require(existing == null || existing.type == ProjectFiles.PREFAB) { "Path belongs to a different asset type" }
        return existing ?: ProjectAsset(
            Uuid.random().toString(),
            path.fileName.toString(),
            ProjectFiles.PREFAB,
            relative,
        ).also { add(listOf(it)) }
    }

    /**
     * Copies an OBJ, glTF or GLB model with its dependencies (MTL files, buffers, images) into this project.
     * glTF imports also record [options] and generate a linked-prefab source mirroring the node hierarchy.
     * Nothing is left behind when the import fails.
     */
    fun importModel(
        source: Path,
        options: ModelImportOptions = ModelImportOptions(),
    ): ProjectAsset = importModelReport(source, options).asset

    /** Like [importModel], also returning warnings about imported data the renderer does not use yet. */
    fun importModelReport(
        source: Path,
        options: ModelImportOptions = ModelImportOptions(),
    ): ModelImport {
        val fileName = source.fileName.toString()
        val gltf = ModelDependencies.isGltf(fileName)
        require(gltf || fileName.endsWith(".obj", true)) { "Choose an OBJ, glTF or GLB file" }
        val original = source.toAbsolutePath().normalize()
        val files = ModelDependencies.collect(source)
        val id = Uuid.random().toString()
        val folder = "${ProjectFiles.ASSETS_DIRECTORY}/$id"
        var commonRoot = original.parent
        for (dependency in files) {
            while (!dependency.startsWith(commonRoot)) commonRoot = commonRoot.parent
        }
        val copies = files.map { dependency -> dependency to "$folder/${commonRoot.relativize(dependency).toString().replace('\\', '/')}" }
        val modelPath = copies.first { it.first == original }.second
        try {
            copies.forEach { (dependency, destination) ->
                val target = resolve(destination)
                require(!Files.exists(target)) { "Filename conflict: $destination" }
                Files.createDirectories(target.parent)
                Files.copy(dependency, target)
            }
            val scene = ModelLoader.loadScene(resolve(modelPath).toString(), options.settings)
            val meshes = scene.meshes
            require(meshes.isNotEmpty()) { "Model contains no meshes" }
            require(meshes.size == 1 || meshes.all { it.name.isNotBlank() }) { "Model has unnamed meshes; references would be ambiguous" }
            val meshNames = meshes.map { it.name.ifBlank { "mesh" } }
            require(meshNames.distinct().size == meshNames.size) { "Model has duplicate mesh names: $meshNames" }
            val settings =
                if (gltf) {
                    mapOf(ModelImportOptions.FORMAT to fileName.substringAfterLast('.').lowercase()) + options.toMap()
                } else {
                    mapOf(ModelImportOptions.FORMAT to "obj", "triangulate" to "true", "generateNormals" to "true")
                }
            val modelName = fileName.substringBeforeLast('.')
            val model = ProjectAsset(id, modelName, ProjectFiles.MODEL, modelPath, settings = settings, meshNames = meshNames)
            val textures =
                (copies.map { it.second } + importedTextureFiles(modelPath, scene))
                    .distinct()
                    .filter(::isImage)
                    .map { target ->
                        ProjectAsset(Uuid.random().toString(), Path.of(target).fileName.toString(), ProjectFiles.TEXTURE, target)
                    }
            add(listOf(model) + textures)
            if (gltf && scene.hierarchical) {
                val prefab =
                    ProjectAsset(
                        Uuid.random().toString(),
                        "$modelName.prefab.json",
                        ProjectFiles.PREFAB,
                        "${Path.of(modelPath).parent.toString().replace('\\', '/')}/$modelName.prefab.json",
                    )
                writePrefab(model, scene, options, prefab.path)
                add(listOf(prefab))
                return ModelImport(
                    model.copy(settings = settings + (ModelImportOptions.PREFAB to prefab.id)).also(::replace),
                    scene.warnings,
                )
            }
            return ModelImport(model, scene.warnings)
        } catch (error: Throwable) {
            if (assets.any { it.path.startsWith("$folder/") }) {
                update(file.copy(assets = assets.filterNot { it.path.startsWith("$folder/") }))
            }
            if (Files.exists(resolve(folder))) {
                Files.walk(resolve(folder)).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists) }
            }
            throw error
        }
    }

    /** Catalogs image files that a reimported model references but the catalog does not know yet. */
    fun catalogTextures(
        model: ProjectAsset,
        scene: ModelScene,
    ) {
        val missing = importedTextureFiles(model.path, scene).filter { isImage(it) && referenceForPath(it) == null }
        if (missing.isNotEmpty()) {
            add(
                missing.map {
                    ProjectAsset(Uuid.random().toString(), Path.of(it).fileName.toString(), ProjectFiles.TEXTURE, it)
                },
            )
        }
    }

    /** Regenerates a glTF model's prefab source after a successful reimport; object IDs stay stable for linked instances. */
    fun syncPrefab(
        model: ProjectAsset,
        scene: ModelScene,
    ) {
        val prefabId = model.settings[ModelImportOptions.PREFAB] ?: return
        if (scene.hierarchical) writePrefab(model, scene, ModelImportOptions.from(model.settings), asset(prefabId).path)
    }

    private fun importedTextureFiles(
        modelPath: String,
        scene: ModelScene,
    ): List<String> =
        scene.meshes
            .flatMap { listOfNotNull(it.importedTexture, it.material?.normalTexture) }
            .distinct()
            .map { texturePath(modelPath, it) }

    private fun texturePath(
        modelPath: String,
        texture: String,
    ): String =
        (Path.of(modelPath).parent ?: Path.of(""))
            .resolve(texture.replace('\\', '/'))
            .normalize()
            .toString()
            .replace('\\', '/')

    private fun isImage(path: String) = path.endsWith(".png", true) || path.endsWith(".jpg", true) || path.endsWith(".jpeg", true)

    private fun writePrefab(
        model: ProjectAsset,
        scene: ModelScene,
        options: ModelImportOptions,
        path: String,
    ) {
        val file = ModelPrefab.build(model.id, scene, options) { texture -> referenceForPath(texturePath(model.path, texture)) }
        SceneFiles.write(resolve(path), file)
    }

    /** Copies a WAV or Ogg Vorbis sound into the catalog after checking that it can be read. */
    fun importAudio(source: Path): ProjectAsset {
        require(AudioFiles.isAudio(source.fileName.toString())) { "Choose a WAV or Ogg Vorbis file" }
        require(Files.isRegularFile(source)) { "Missing sound '$source'" }
        AudioFiles.inspect(source)
        val id = Uuid.random().toString()
        val path = "${ProjectFiles.ASSETS_DIRECTORY}/$id/${source.fileName}"
        val target = resolve(path)
        Files.createDirectories(target.parent)
        Files.copy(source, target)
        return ProjectAsset(id, source.fileName.toString(), ProjectFiles.AUDIO, path).also { add(listOf(it)) }
    }

    /** Copies an image into the catalog. */
    fun importTexture(source: Path): ProjectAsset {
        require(
            source.fileName.toString().let {
                it.endsWith(".png", true) || it.endsWith(".jpg", true) || it.endsWith(".jpeg", true)
            },
        ) { "Choose a PNG or JPEG file" }
        require(Files.isRegularFile(source)) { "Missing texture '$source'" }
        val id = Uuid.random().toString()
        val path = "${ProjectFiles.ASSETS_DIRECTORY}/$id/${source.fileName}"
        val target = resolve(path)
        Files.createDirectories(target.parent)
        Files.copy(source, target)
        return ProjectAsset(id, source.fileName.toString(), ProjectFiles.TEXTURE, path).also { add(listOf(it)) }
    }
}
