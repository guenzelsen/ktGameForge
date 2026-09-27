package com.kotlin.game.engine.scene

import com.google.gson.GsonBuilder
import com.google.gson.JsonParseException
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

data class SceneFile(
    val version: Int = CURRENT_VERSION,
    val objects: List<ObjectFile> = emptyList(),
    val skybox: List<String>? = null
) {
    companion object { const val CURRENT_VERSION = 1 }
}

data class ObjectFile(
    val id: String,
    val name: String,
    val position: List<Float> = listOf(0f, 0f, 0f),
    val rotation: List<Float> = listOf(0f, 0f, 0f),
    val scale: List<Float> = listOf(1f, 1f, 1f),
    val geometry: GeometryFile? = null,
    val texture: String? = null,
    val useGravity: Boolean = false,
    val children: List<ObjectFile> = emptyList()
)

data class GeometryFile(val type: String, val path: String? = null, val mesh: Int? = null, val size: Float? = null)

object SceneFiles {
    private val gson = GsonBuilder().setPrettyPrinting().create()

    fun read(path: Path): SceneFile = try {
        decode(Files.readString(path))
    } catch (error: java.io.IOException) {
        throw IllegalArgumentException("Could not read scene '$path': ${error.message}", error)
    }

    fun write(path: Path, file: SceneFile) {
        validate(file)
        Files.writeString(path, encode(file))
    }

    fun encode(file: SceneFile): String {
        validate(file)
        return gson.toJson(file)
    }

    fun decode(json: String): SceneFile {
        val file = try { gson.fromJson(json, SceneFile::class.java) }
        catch (error: JsonParseException) { throw IllegalArgumentException("Invalid scene JSON: ${error.message}", error) }
        requireNotNull(file) { "Scene file is empty" }
        validate(file)
        return file
    }

    fun validate(file: SceneFile) {
        require(file.version == SceneFile.CURRENT_VERSION) { "Unsupported scene version ${file.version}; expected ${SceneFile.CURRENT_VERSION}" }
        val ids = HashSet<UUID>()
        fun check(objectFile: ObjectFile) {
            val id = try { UUID.fromString(objectFile.id) } catch (error: Exception) { throw IllegalArgumentException("Invalid object ID '${objectFile.id}'", error) }
            require(ids.add(id)) { "Duplicate object ID $id" }
            require(objectFile.position.size == 3 && objectFile.rotation.size == 3 && objectFile.scale.size == 3) { "Object $id needs three transform values per vector" }
            require((objectFile.position + objectFile.rotation + objectFile.scale).all { it.isFinite() }) { "Object $id has a nonfinite transform" }
            objectFile.geometry?.let { geometry ->
                when (geometry.type) {
                    "cube" -> Unit
                    "floor" -> require(geometry.size != null && geometry.size.isFinite() && geometry.size > 0f) { "Floor size must be positive" }
                    "model" -> {
                        require(geometry.path != null && geometry.mesh != null && geometry.mesh >= 0) { "Model needs a path and mesh index" }
                        assetPath(geometry.path)
                    }
                    else -> throw IllegalArgumentException("Unknown geometry type '${geometry.type}'")
                }
            }
            objectFile.texture?.let(::assetPath)
            objectFile.children.forEach(::check)
        }
        file.objects.forEach(::check)
        file.skybox?.let { paths ->
            require(paths.size == 6) { "Skybox needs six image paths" }
            paths.forEach(::assetPath)
        }
    }

    fun assetPath(path: String): String {
        require(path.isNotBlank() && !path.startsWith('/') && !path.contains('\\') && path.split('/').all { it != ".." && it != "." && it.isNotBlank() }) { "Invalid asset path '$path'" }
        return path
    }
}
