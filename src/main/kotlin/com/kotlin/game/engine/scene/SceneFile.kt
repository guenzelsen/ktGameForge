package com.kotlin.game.engine.scene

import com.google.gson.GsonBuilder
import com.google.gson.JsonParseException
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

data class SceneFile(
    val version: Int = CURRENT_VERSION,
    val objects: List<ObjectFile> = emptyList(),
    val skybox: List<String>? = null,
    val settings: SceneSettings? = null
) {
    companion object { const val CURRENT_VERSION = 2 }
}

data class ObjectFile(
    val id: String = "",
    val name: String = "GameObject",
    val position: List<Float> = listOf(0f, 0f, 0f),
    val rotation: List<Float> = listOf(0f, 0f, 0f),
    val scale: List<Float> = listOf(1f, 1f, 1f),
    val geometry: GeometryFile? = null,
    val texture: String? = null,
    val useGravity: Boolean = false,
    val children: List<ObjectFile> = emptyList(),
    val components: List<ComponentFile>? = null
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
        try { validate(file) }
        catch (error: NullPointerException) { throw IllegalArgumentException("Scene contains null for a required field", error) }
        return file
    }

    fun validate(file: SceneFile) {
        require(file.version in 1..SceneFile.CURRENT_VERSION) { "Unsupported scene version ${file.version}; expected ${SceneFile.CURRENT_VERSION}" }
        file.settings?.let {
            require(it.spawn.size == 3 && it.spawn.all(Float::isFinite)) { "Invalid player spawn" }
            require(it.shadowResolution in setOf(512, 1024, 2048, 4096)) { "Invalid shadow resolution" }
            require(it.shadowBias.isFinite() && it.shadowBias in 0f..0.05f && it.shadowExtent.isFinite() && it.shadowExtent > 0f) { "Invalid shadow settings" }
        }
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
            objectFile.components?.let { components ->
                require(components.map { it.type }.distinct().size == components.size) { "Duplicate component type on $id" }
                components.forEach { c ->
                    require(c.type in setOf("meshRenderer", "collider", "rigidBody", "light", "interactable", "behavior")) { "Unknown component '${c.type}'" }
                    require(c.body in setOf("static", "dynamic", "trigger")) { "Unknown body type '${c.body}'" }
                    require(c.lightKind in setOf("point", "directional")) { "Unknown light type" }
                    require(c.center.size == 3 && c.center.all(Float::isFinite)) { "Invalid collider center" }
                    require(c.halfExtents.size == 3 && c.halfExtents.all { it.isFinite() && it > 0f }) { "Collider extents must be positive" }
                    require(c.color.size == 3 && c.color.all { it.isFinite() && it in 0f..1f }) { "Invalid component color" }
                    require(listOf(c.range, c.distance, c.shininess).all { it.isFinite() && it > 0f }) { "Component ranges must be positive" }
                    require(listOf(c.intensity, c.specular, c.travel).all { it.isFinite() && it >= 0f }) { "Invalid component value" }
                    if (c.type == "behavior") require(Components.knownBehavior(c.behavior)) { "Unknown behavior '${c.behavior}'" }
                    c.target?.let { UUID.fromString(it) }
                    c.texture?.let(::assetPath)
                }
            }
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
