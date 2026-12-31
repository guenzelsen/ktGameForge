package io.github.guenzelsen.ktGameForge.sample

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path

/** Writes external glTF 2.0 props (`.gltf`, `.bin`, two PNGs) made of boxes that share one textured, normal-mapped material. */
object PropModels {
    private const val FACES = 6
    private const val FACE_VERTICES = 4
    private const val FACE_INDICES = 6
    private const val FLOAT_COMPONENT = 5126
    private const val SHORT_COMPONENT = 5123
    private const val HALF = 0.5f

    private val faceNormals =
        listOf(
            floatArrayOf(0f, 0f, 1f),
            floatArrayOf(0f, 0f, -1f),
            floatArrayOf(1f, 0f, 0f),
            floatArrayOf(-1f, 0f, 0f),
            floatArrayOf(0f, 1f, 0f),
            floatArrayOf(0f, -1f, 0f),
        )

    /** The unit cube buffer: positions, normals, uvs, then indices. */
    private fun cubeBuffer(): ByteArray {
        val vertexCount = FACES * FACE_VERTICES
        val buffer =
            ByteBuffer
                .allocate(
                    vertexCount * (3 + 3 + 2) * Float.SIZE_BYTES + FACES * FACE_INDICES * Short.SIZE_BYTES,
                ).order(ByteOrder.LITTLE_ENDIAN)
        val positions = ArrayList<FloatArray>()
        val corners = listOf(floatArrayOf(-1f, -1f), floatArrayOf(1f, -1f), floatArrayOf(1f, 1f), floatArrayOf(-1f, 1f))
        for (normal in faceNormals) {
            val tangent = if (kotlin.math.abs(normal[1]) > 0f) floatArrayOf(1f, 0f, 0f) else floatArrayOf(0f, 1f, 0f)
            val bitangent =
                floatArrayOf(
                    normal[1] * tangent[2] - normal[2] * tangent[1],
                    normal[2] * tangent[0] - normal[0] * tangent[2],
                    normal[0] * tangent[1] - normal[1] * tangent[0],
                )
            for (corner in corners) {
                positions.add(
                    FloatArray(3) {
                        normal[it] * HALF +
                            (tangent[it] * corner[0] + bitangent[it] * corner[1]) * HALF
                    },
                )
            }
        }
        positions.forEach { p -> p.forEach(buffer::putFloat) }
        faceNormals.forEach { n -> repeat(FACE_VERTICES) { n.forEach(buffer::putFloat) } }
        repeat(FACES) { floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f).forEach(buffer::putFloat) }
        for (face in 0 until FACES) {
            val base = face * FACE_VERTICES
            // Corners wind counter-clockwise only for some faces; reverse the rest so every face points outwards.
            val flip = windingFlipped(positions, base, faceNormals[face])
            val order = if (flip) intArrayOf(0, 2, 1, 0, 3, 2) else intArrayOf(0, 1, 2, 0, 2, 3)
            order.forEach { buffer.putShort((base + it).toShort()) }
        }
        return buffer.array()
    }

    private fun windingFlipped(
        positions: List<FloatArray>,
        base: Int,
        normal: FloatArray,
    ): Boolean {
        val a = positions[base]
        val b = positions[base + 1]
        val c = positions[base + 2]
        val ab = FloatArray(3) { b[it] - a[it] }
        val ac = FloatArray(3) { c[it] - a[it] }
        val cross = floatArrayOf(ab[1] * ac[2] - ab[2] * ac[1], ab[2] * ac[0] - ab[0] * ac[2], ab[0] * ac[1] - ab[1] * ac[0])
        return cross[0] * normal[0] + cross[1] * normal[1] + cross[2] * normal[2] < 0f
    }

    /**
     * Writes `<name>.gltf` and its buffer into [directory], referencing [baseColor] and [normalMap] (files that sit
     * next to it). Returns the glTF path.
     */
    fun write(
        directory: Path,
        name: String,
        root: PropPart,
        baseColor: String,
        normalMap: String,
    ): Path {
        Files.createDirectories(directory)
        val data = cubeBuffer()
        val vertexCount = FACES * FACE_VERTICES
        Files.write(directory.resolve("$name.bin"), data)
        val nodes = ArrayList<String>()

        fun add(part: PropPart): Int {
            val children = part.children.map(::add)
            val index = nodes.size
            val parts =
                mutableListOf(
                    "\"name\":\"${part.name}\"",
                    "\"mesh\":0",
                    "\"translation\":${part.translation}",
                    "\"scale\":${part.size}",
                )
            if (children.isNotEmpty()) parts.add("\"children\":$children")
            nodes.add("{${parts.joinToString(",")}}")
            return index
        }
        val rootIndex = add(root)
        val positionBytes = vertexCount * 3 * Float.SIZE_BYTES
        val uvBytes = vertexCount * 2 * Float.SIZE_BYTES
        val indexBytes = FACES * FACE_INDICES * Short.SIZE_BYTES
        val json = """{"asset":{"version":"2.0"},"scene":0,"scenes":[{"nodes":[$rootIndex]}],"nodes":[${nodes.joinToString(",")}],
"meshes":[{"name":"Block","primitives":[{"attributes":{"POSITION":0,"NORMAL":1,"TEXCOORD_0":2},"indices":3,"material":0}]}],
"materials":[{"name":"Surface","pbrMetallicRoughness":{"baseColorFactor":[1,1,1,1],"baseColorTexture":{"index":0},"metallicFactor":0,"roughnessFactor":1},"normalTexture":{"index":1}}],
"textures":[{"source":0},{"source":1}],"images":[{"uri":"$baseColor"},{"uri":"$normalMap"}],
"accessors":[{"bufferView":0,"componentType":$FLOAT_COMPONENT,"count":$vertexCount,"type":"VEC3","min":[-$HALF,-$HALF,-$HALF],"max":[$HALF,$HALF,$HALF]},
{"bufferView":1,"componentType":$FLOAT_COMPONENT,"count":$vertexCount,"type":"VEC3"},
{"bufferView":2,"componentType":$FLOAT_COMPONENT,"count":$vertexCount,"type":"VEC2"},
{"bufferView":3,"componentType":$SHORT_COMPONENT,"count":${FACES * FACE_INDICES},"type":"SCALAR"}],
"bufferViews":[{"buffer":0,"byteOffset":0,"byteLength":$positionBytes},{"buffer":0,"byteOffset":$positionBytes,"byteLength":$positionBytes},
{"buffer":0,"byteOffset":${2 * positionBytes},"byteLength":$uvBytes},{"buffer":0,"byteOffset":${2 * positionBytes + uvBytes},"byteLength":$indexBytes}],
"buffers":[{"uri":"$name.bin","byteLength":${data.size}}]}"""
        val file = directory.resolve("$name.gltf")
        Files.writeString(file, json)
        return file
    }
}
