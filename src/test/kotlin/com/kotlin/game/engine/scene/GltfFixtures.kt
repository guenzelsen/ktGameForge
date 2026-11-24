package com.kotlin.game.engine.scene

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64

/** Writes tiny glTF 2.0 files for import tests. */
object GltfFixtures {
    /** A valid 1x1 PNG. */
    val PNG: ByteArray = Base64.getDecoder().decode(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
    )

    /** One triangle: positions, normals, uvs, indices. */
    private fun triangleBuffer(): ByteArray {
        val buffer = ByteBuffer.allocate(TRIANGLE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        floatArrayOf(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f).forEach(buffer::putFloat)
        floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f).forEach(buffer::putFloat)
        floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f).forEach(buffer::putFloat)
        buffer.putShort(0).putShort(1).putShort(2).putShort(0)
        return buffer.array()
    }

    /**
     * Node description: [name], optional JSON [extra] fields such as translation/rotation/scale,
     * mesh flag and child indices.
     */
    data class Node(val name: String, val extra: String = "", val mesh: Boolean = false, val children: List<Int> = emptyList())

    /** Default room: Room (translated) -> Wall (rotated 90 degrees about Y, scaled 2, mesh), Floor (mesh). */
    val ROOM = listOf(
        Node("Room", "\"translation\":[1,0,0]", children = listOf(1, 2)),
        Node("Wall", "\"rotation\":[0,0.70710678,0,0.70710678],\"scale\":[2,2,2]", mesh = true),
        Node("Floor", "\"translation\":[0,-1,0]", mesh = true),
    )

    private fun json(nodes: List<Node>, bufferUri: String?, imageUri: String?, bufferView: Boolean = false, material: String): String {
        val nodeJson = nodes.joinToString(",") { node ->
            val parts = ArrayList<String>()
            parts.add("\"name\":\"${node.name}\"")
            if (node.extra.isNotEmpty()) parts.add(node.extra)
            if (node.mesh) parts.add("\"mesh\":0")
            if (node.children.isNotEmpty()) parts.add("\"children\":${node.children}")
            "{${parts.joinToString(",")}}"
        }
        val buffer = if (bufferUri != null) "{\"uri\":\"$bufferUri\",\"byteLength\":$TRIANGLE_BYTES}" else "{\"byteLength\":$TRIANGLE_BYTES}"
        val images = when {
            imageUri != null -> ",\"images\":[{\"uri\":\"$imageUri\"}],\"textures\":[{\"source\":0}]"
            bufferView -> ",\"images\":[{\"bufferView\":4,\"mimeType\":\"image/png\"}],\"textures\":[{\"source\":0}]"
            else -> ""
        }
        val extraView = if (bufferView) ",{\"buffer\":0,\"byteOffset\":$TRIANGLE_BYTES,\"byteLength\":${PNG.size}}" else ""
        return """{"asset":{"version":"2.0"},"scene":0,"scenes":[{"nodes":[0]}],"nodes":[$nodeJson],
"meshes":[{"name":"Tri","primitives":[{"attributes":{"POSITION":0,"NORMAL":1,"TEXCOORD_0":2},"indices":3,"material":0}]}],
"materials":[$material],
"accessors":[{"bufferView":0,"componentType":5126,"count":3,"type":"VEC3","min":[0,0,0],"max":[1,1,0]},
{"bufferView":1,"componentType":5126,"count":3,"type":"VEC3"},{"bufferView":2,"componentType":5126,"count":3,"type":"VEC2"},
{"bufferView":3,"componentType":5123,"count":3,"type":"SCALAR"}],
"bufferViews":[{"buffer":0,"byteOffset":0,"byteLength":36},{"buffer":0,"byteOffset":36,"byteLength":36},
{"buffer":0,"byteOffset":72,"byteLength":24},{"buffer":0,"byteOffset":96,"byteLength":8}$extraView],
"buffers":[$buffer]$images}"""
    }

    private fun materialJson(texture: Boolean, extras: String = ""): String {
        val base = if (texture) ",\"baseColorTexture\":{\"index\":0}" else ""
        return "{\"name\":\"Mat\",\"pbrMetallicRoughness\":{\"baseColorFactor\":[0.5,0.25,1,1]$base}$extras}"
    }

    /** Writes `<name>.gltf`, `<name>.bin` and optionally `<name>.png` into [directory]; returns the gltf path. */
    fun writeExternal(directory: Path, name: String = "room", nodes: List<Node> = ROOM, texture: Boolean = true, extras: String = ""): Path {
        Files.createDirectories(directory)
        Files.write(directory.resolve("$name.bin"), triangleBuffer())
        if (texture) Files.write(directory.resolve("$name.png"), PNG)
        val file = directory.resolve("$name.gltf")
        Files.writeString(file, json(nodes, "$name.bin", if (texture) "$name.png" else null, material = materialJson(texture, extras)))
        return file
    }

    /** Writes a `.glb` with an embedded buffer and an embedded PNG base color texture. */
    fun writeBinary(directory: Path, name: String = "room", nodes: List<Node> = ROOM): Path {
        Files.createDirectories(directory)
        val body = triangleBuffer() + PNG
        val padded = body + ByteArray((4 - body.size % 4) % 4)
        val text = json(nodes, null, null, bufferView = true, material = materialJson(true))
            .replace("\"byteLength\":$TRIANGLE_BYTES}]", "\"byteLength\":${padded.size}}]")
        val jsonBytes = text.toByteArray().let { it + ByteArray((4 - it.size % 4) % 4) { ' '.code.toByte() } }
        val out = ByteArrayOutputStream()
        fun int(value: Int) = out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array())
        int(GLB_MAGIC); int(2); int(12 + 8 + jsonBytes.size + 8 + padded.size)
        int(jsonBytes.size); int(CHUNK_JSON); out.write(jsonBytes)
        int(padded.size); int(CHUNK_BIN); out.write(padded)
        val file = directory.resolve("$name.glb")
        Files.write(file, out.toByteArray())
        return file
    }

    private const val TRIANGLE_BYTES = 104
    private const val GLB_MAGIC = 0x46546C67
    private const val CHUNK_JSON = 0x4E4F534A
    private const val CHUNK_BIN = 0x004E4942
}
