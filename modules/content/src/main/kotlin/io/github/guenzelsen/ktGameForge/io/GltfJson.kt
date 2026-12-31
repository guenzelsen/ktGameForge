package io.github.guenzelsen.ktGameForge.io

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

/** Reads the JSON document of a glTF or GLB file for data that Assimp does not expose. */
object GltfJson {
    private const val GLB_HEADER_BYTES = 12
    private const val GLB_CHUNK_HEADER_BYTES = 8
    private const val GLB_JSON_CHUNK = 0x4E4F534A
    private const val MAX_JSON_BYTES = 64 * 1024 * 1024
    private const val GLB_EXTENSION = ".glb"

    /** Returns the document's JSON text. */
    fun text(model: Path): String = if (model.fileName.toString().endsWith(GLB_EXTENSION, true)) glbJson(model) else Files.readString(model)

    /** Parses the document, throwing [IllegalArgumentException] when it is not valid JSON. */
    fun read(model: Path): JsonObject =
        try {
            JsonParser.parseString(text(model)).asJsonObject
        } catch (error: java.io.IOException) {
            throw IllegalArgumentException("Cannot read model '$model': ${error.message}")
        } catch (error: RuntimeException) {
            throw IllegalArgumentException("Invalid glTF JSON in $model: ${error.message}")
        }

    /**
     * Returns each animation channel's sampler interpolation (`LINEAR`, `STEP`, `CUBICSPLINE`), keyed by
     * animation index, target node name and target path (`translation`, `rotation` or `scale`).
     */
    fun interpolations(model: Path): Map<Triple<Int, String, String>, String> {
        val root = read(model)
        val nodes = root.getAsJsonArray("nodes")
        val result = HashMap<Triple<Int, String, String>, String>()
        root.getAsJsonArray("animations")?.forEachIndexed { index, animation ->
            val body = animation.asJsonObject
            val samplers = body.getAsJsonArray("samplers") ?: return@forEachIndexed
            body.getAsJsonArray("channels")?.forEach { channel ->
                val target = channel.asJsonObject.getAsJsonObject("target") ?: return@forEach
                val node = target.get("node")?.asInt ?: return@forEach
                val name =
                    nodes
                        ?.get(node)
                        ?.asJsonObject
                        ?.get("name")
                        ?.asString ?: return@forEach
                val sampler = samplers.get(channel.asJsonObject.get("sampler").asInt).asJsonObject
                result[Triple(index, name, target.get("path").asString)] = sampler.get("interpolation")?.asString ?: "LINEAR"
            }
        }
        return result
    }

    private fun glbJson(model: Path): String =
        Files.newInputStream(model).use { input ->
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
