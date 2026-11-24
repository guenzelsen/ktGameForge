package com.kotlin.game.engine.assets

import com.google.gson.GsonBuilder
import com.kotlin.game.engine.document.SceneFiles
import com.kotlin.game.engine.io.AtomicFiles
import com.kotlin.game.engine.scene.SceneFile
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

/** Reads and writes a project catalog without depending on its absolute location. */
object ProjectFiles {
    const val FILE_NAME = "project.json"
    const val ASSETS_DIRECTORY = "assets"
    const val SCENES_DIRECTORY = "scenes"
    const val MODEL = "model"
    const val TEXTURE = "texture"
    const val PREFAB = "prefab"
    private val gson = GsonBuilder().setPrettyPrinting().create()

    /** Creates a blank portable project without replacing an existing project document. */
    fun create(root: Path): Project {
        val location = root.toAbsolutePath().normalize()
        require(!Files.exists(location.resolve(FILE_NAME))) { "Project already exists at $location" }
        Files.createDirectories(location.resolve(ASSETS_DIRECTORY))
        Files.createDirectories(location.resolve(SCENES_DIRECTORY))
        val project = Project(location, ProjectFile())
        project.save()
        SceneFiles.write(project.startupScene, SceneFile())
        return project
    }

    /** Opens a project folder or its project.json document. */
    fun open(path: Path): Project {
        val document = if (Files.isDirectory(path)) path.resolve(FILE_NAME) else path
        val root = document.toAbsolutePath().normalize().parent
        val file =
            try {
                gson.fromJson(Files.readString(document), ProjectFile::class.java)
            } catch (
                error: Exception,
            ) {
                throw IllegalArgumentException("Could not read project '$document': ${error.message}", error)
            }
        requireNotNull(file) { "Empty project document" }
        validate(file)
        return Project(root, file)
    }

    /** Validates IDs and paths before project data is used or written. */
    fun validate(file: ProjectFile) {
        require(file.version == ProjectFile.CURRENT_VERSION) { "Unsupported project version ${file.version}" }
        require(file.startupScene.startsWith("$SCENES_DIRECTORY/")) { "Startup scene must be in scenes/" }
        SceneFiles.assetPath(file.startupScene)
        val ids = HashSet<String>()
        val paths = HashSet<String>()
        file.assets.forEach { asset ->
            UUID.fromString(asset.id)
            require(ids.add(asset.id)) { "Duplicate asset ID ${asset.id}" }
            require(asset.type == MODEL || asset.type == TEXTURE || asset.type == PREFAB) { "Unknown asset type '${asset.type}'" }
            require(asset.name.isNotBlank()) { "Asset name is empty" }
            require(asset.path.startsWith("$ASSETS_DIRECTORY/")) { "Asset must be inside assets/" }
            SceneFiles.assetPath(asset.path)
            SceneFiles.assetPath(asset.source)
            require(paths.add(asset.path)) { "Duplicate asset path ${asset.path}" }
            require(asset.meshNames.distinct().size == asset.meshNames.size) { "Ambiguous mesh names in ${asset.name}" }
            if (asset.type == MODEL && ModelDependencies.isGltf(asset.path)) ModelImportOptions.from(asset.settings)
        }
    }

    internal fun write(project: Project) {
        validate(project.file)
        AtomicFiles.write(project.root.resolve(FILE_NAME), gson.toJson(project.file))
    }
}
