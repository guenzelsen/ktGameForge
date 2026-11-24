package com.kotlin.game.engine.assets

import com.google.gson.JsonParser
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

/** Inspects local model dependencies (OBJ/MTL/textures, glTF buffers/images) before any project files are copied. */
object ModelDependencies {
    private const val DATA_URI_PREFIX = "data:"
    private const val GLB_HEADER_BYTES = 12
    private const val GLB_CHUNK_HEADER_BYTES = 8
    private const val GLB_JSON_CHUNK = 0x4E4F534A
    private const val MAX_JSON_BYTES = 64 * 1024 * 1024
    private val GLTF_EXTENSIONS = setOf("gltf", "glb")

    /** Returns true when [path] names a glTF or GLB model. */
    fun isGltf(path: String): Boolean = path.substringAfterLast('.', "").lowercase() in GLTF_EXTENSIONS

    /**
     * Returns the model file and every local file it needs, reporting missing dependencies.
     * Embedded glTF data URIs and GLB chunks need no extra files.
     */
    fun collect(source: Path): List<Path> {
        val model = source.toAbsolutePath().normalize()
        require(Files.isRegularFile(model)) { "Missing model '$model'" }
        val files = linkedSetOf(model)
        fun dependency(name: String, owner: Path): Path {
            val normalized = name.trim().replace('\\', '/')
            require(normalized.isNotBlank() && !normalized.startsWith('/') && !normalized.contains(':')) { "Invalid dependency '$name' in $owner" }
            val path = owner.parent.resolve(normalized).normalize()
            require(Files.isRegularFile(path)) { "Missing dependency '$name' referenced by $owner" }
            return path
        }
        if (isGltf(model.fileName.toString())) {
            gltfUris(model).forEach { uri -> files.add(dependency(decode(uri), model)) }
            return files.toList()
        }
        Files.readAllLines(model).forEach { line ->
            if (line.trimStart().startsWith("mtllib ")) {
                val mtl = dependency(line.trim().substringAfter(' '), model)
                files.add(mtl)
                Files.readAllLines(mtl).forEach { materialLine ->
                    if (materialLine.trimStart().startsWith("map_Kd ")) {
                        val texture = materialLine.trim().substringAfter(' ').trim()
                        require(!texture.startsWith('-')) { "Unsupported diffuse texture options in $mtl: $texture" }
                        files.add(dependency(texture, mtl))
                    }
                }
            }
        }
        return files.toList()
    }

    private fun decode(uri: String): String = URLDecoder.decode(uri.replace("+", "%2B"), StandardCharsets.UTF_8)

    private fun gltfUris(model: Path): List<String> {
        val json = try {
            if (model.fileName.toString().endsWith(".glb", true)) glbJson(model) else Files.readString(model)
        } catch (error: java.io.IOException) {
            throw IllegalArgumentException("Cannot read model '$model': ${error.message}")
        }
        val root = try {
            JsonParser.parseString(json).asJsonObject
        } catch (error: RuntimeException) {
            throw IllegalArgumentException("Invalid glTF JSON in $model: ${error.message}")
        }
        return listOf("buffers", "images").flatMap { key ->
            root.getAsJsonArray(key)?.mapNotNull { entry -> entry.asJsonObject.get("uri")?.asString } ?: emptyList()
        }.filterNot { it.startsWith(DATA_URI_PREFIX) }
    }

    private fun glbJson(model: Path): String = Files.newInputStream(model).use { input ->
        val header = input.readNBytes(GLB_HEADER_BYTES + GLB_CHUNK_HEADER_BYTES)
        require(header.size == GLB_HEADER_BYTES + GLB_CHUNK_HEADER_BYTES) { "Invalid GLB file $model" }
        val buffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        buffer.position(GLB_HEADER_BYTES)
        val length = buffer.int
        require(buffer.int == GLB_JSON_CHUNK && length in 0..MAX_JSON_BYTES) { "GLB file $model has no JSON chunk" }
        val bytes = input.readNBytes(length)
        require(bytes.size == length) { "GLB file $model is truncated" }
        String(bytes, StandardCharsets.UTF_8)
    }
}
