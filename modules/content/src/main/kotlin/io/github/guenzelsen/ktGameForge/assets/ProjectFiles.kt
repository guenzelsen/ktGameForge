package io.github.guenzelsen.ktGameForge.assets

import com.google.gson.GsonBuilder
import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.io.AtomicFiles
import io.github.guenzelsen.ktGameForge.scene.SceneFile
import java.nio.file.Files
import java.nio.file.Path
import kotlin.uuid.Uuid

/** Reads and writes a project catalog without depending on its absolute location. */
object ProjectFiles {
    const val FILE_NAME = "project.json"
    const val ASSETS_DIRECTORY = "assets"
    const val SCENES_DIRECTORY = "scenes"
    const val MODEL = "model"
    const val TEXTURE = "texture"
    const val PREFAB = "prefab"
    const val AUDIO = "audio"
    private const val FIRST_LEVEL = "$SCENES_DIRECTORY/main.scene.json"
    private val gson = GsonBuilder().setPrettyPrinting().create()

    /** Creates a blank portable project without replacing an existing project document. */
    fun create(root: Path): Project {
        val location = root.toAbsolutePath().normalize()
        require(!Files.exists(location.resolve(FILE_NAME))) { "Project already exists at $location" }
        Files.createDirectories(location.resolve(ASSETS_DIRECTORY))
        Files.createDirectories(location.resolve(SCENES_DIRECTORY))
        val project = Project(location, ProjectFile(id = Uuid.random().toString(), levels = listOf(FIRST_LEVEL)))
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
        try {
            validate(file)
        } catch (error: NullPointerException) {
            throw IllegalArgumentException("Project contains null for a required field", error)
        }
        return Project(root, file)
    }

    /** Validates IDs and paths before project data is used or written. */
    fun validate(file: ProjectFile) {
        require(file.version == ProjectFile.CURRENT_VERSION) { "Unsupported project version ${file.version}" }
        require(runCatching { Uuid.parse(file.id) }.isSuccess) { "Project needs a valid id" }
        // Gson stores an explicit null despite the declared type.
        @Suppress("USELESS_CAST")
        requireNotNull(file.title as String?) { "Project title is null" }
        require(file.levels.isNotEmpty()) { "Project needs at least one level" }
        require(file.levels.distinct().size == file.levels.size) { "A scene is listed as a level twice" }
        file.levels.forEach {
            require(it.startsWith("$SCENES_DIRECTORY/")) { "Level '$it' must be in scenes/" }
            SceneFiles.assetPath(it)
        }
        val ids = HashSet<String>()
        val paths = HashSet<String>()
        file.assets.forEach { asset ->
            val _ = Uuid.parse(asset.id)
            require(ids.add(asset.id)) { "Duplicate asset ID ${asset.id}" }
            require(asset.type in setOf(MODEL, TEXTURE, PREFAB, AUDIO)) { "Unknown asset type '${asset.type}'" }
            require(asset.name.isNotBlank()) { "Asset name is empty" }
            require(asset.path.startsWith("$ASSETS_DIRECTORY/")) { "Asset must be inside assets/" }
            SceneFiles.assetPath(asset.path)
            SceneFiles.assetPath(asset.source)
            require(paths.add(asset.path)) { "Duplicate asset path ${asset.path}" }
            require(asset.type != MODEL || asset.meshNames.isNotEmpty()) { "Model ${asset.name} has no mesh names" }
            require(asset.meshNames.distinct().size == asset.meshNames.size) { "Ambiguous mesh names in ${asset.name}" }
            if (asset.type == MODEL && ModelDependencies.isGltf(asset.path)) ModelImportOptions.from(asset.settings)
        }
    }

    internal fun write(
        root: Path,
        file: ProjectFile,
    ) {
        validate(file)
        AtomicFiles.write(root.resolve(FILE_NAME), gson.toJson(file))
    }
}
