package io.github.guenzelsen.ktGameForge.data

import io.github.guenzelsen.ktGameForge.graphics.resource.MeshData

/** Contains built-in mesh data. */
object Data {
    // Cube Vertices (x, y, z)
    val vertices =
        floatArrayOf(
            // Front Face
            -0.5f,
            0.5f,
            0.5f, // 0 TL
            -0.5f,
            -0.5f,
            0.5f, // 1 BL
            0.5f,
            -0.5f,
            0.5f, // 2 BR
            0.5f,
            0.5f,
            0.5f, // 3 TR
            // Back Face
            0.5f,
            0.5f,
            -0.5f, // 4 TL
            0.5f,
            -0.5f,
            -0.5f, // 5 BL
            -0.5f,
            -0.5f,
            -0.5f, // 6 BR
            -0.5f,
            0.5f,
            -0.5f, // 7 TR
            // Top Face
            -0.5f,
            0.5f,
            -0.5f, // 8 TL
            -0.5f,
            0.5f,
            0.5f, // 9 BL
            0.5f,
            0.5f,
            0.5f, // 10 BR
            0.5f,
            0.5f,
            -0.5f, // 11 TR
            // Bottom Face
            -0.5f,
            -0.5f,
            0.5f, // 12 TL
            -0.5f,
            -0.5f,
            -0.5f, // 13 BL
            0.5f,
            -0.5f,
            -0.5f, // 14 BR
            0.5f,
            -0.5f,
            0.5f, // 15 TR
            // Right Face
            0.5f,
            0.5f,
            0.5f, // 16 TL
            0.5f,
            -0.5f,
            0.5f, // 17 BL
            0.5f,
            -0.5f,
            -0.5f, // 18 BR
            0.5f,
            0.5f,
            -0.5f, // 19 TR
            // Left Face
            -0.5f,
            0.5f,
            -0.5f, // 20 TL
            -0.5f,
            -0.5f,
            -0.5f, // 21 BL
            -0.5f,
            -0.5f,
            0.5f, // 22 BR
            -0.5f,
            0.5f,
            0.5f, // 23 TR
        )

    // Texture Coordinates (u, v)
    val textCoords =
        floatArrayOf(
            // Front
            0.0f,
            1.0f,
            0.0f,
            0.0f,
            1.0f,
            0.0f,
            1.0f,
            1.0f,
            // Back
            0.0f,
            1.0f,
            0.0f,
            0.0f,
            1.0f,
            0.0f,
            1.0f,
            1.0f,
            // Top
            0.0f,
            1.0f,
            0.0f,
            0.0f,
            1.0f,
            0.0f,
            1.0f,
            1.0f,
            // Bottom
            0.0f,
            1.0f,
            0.0f,
            0.0f,
            1.0f,
            0.0f,
            1.0f,
            1.0f,
            // Right
            0.0f,
            1.0f,
            0.0f,
            0.0f,
            1.0f,
            0.0f,
            1.0f,
            1.0f,
            // Left
            0.0f,
            1.0f,
            0.0f,
            0.0f,
            1.0f,
            0.0f,
            1.0f,
            1.0f,
        )

    // Normals
    val normals =
        floatArrayOf(
            // Front Face (Normal points Z+)
            0.0f,
            0.0f,
            1.0f,
            0.0f,
            0.0f,
            1.0f,
            0.0f,
            0.0f,
            1.0f,
            0.0f,
            0.0f,
            1.0f,
            // Back Face (Normal points Z-)
            0.0f,
            0.0f,
            -1.0f,
            0.0f,
            0.0f,
            -1.0f,
            0.0f,
            0.0f,
            -1.0f,
            0.0f,
            0.0f,
            -1.0f,
            // Top Face (Normal points Y+)
            0.0f,
            1.0f,
            0.0f,
            0.0f,
            1.0f,
            0.0f,
            0.0f,
            1.0f,
            0.0f,
            0.0f,
            1.0f,
            0.0f,
            // Bottom Face (Normal points Y-)
            0.0f,
            -1.0f,
            0.0f,
            0.0f,
            -1.0f,
            0.0f,
            0.0f,
            -1.0f,
            0.0f,
            0.0f,
            -1.0f,
            0.0f,
            // Right Face (Normal points X+)
            1.0f,
            0.0f,
            0.0f,
            1.0f,
            0.0f,
            0.0f,
            1.0f,
            0.0f,
            0.0f,
            1.0f,
            0.0f,
            0.0f,
            // Left Face (Normal points X-)
            -1.0f,
            0.0f,
            0.0f,
            -1.0f,
            0.0f,
            0.0f,
            -1.0f,
            0.0f,
            0.0f,
            -1.0f,
            0.0f,
            0.0f,
        )

    // Indices
    val indices =
        intArrayOf(
            // Front
            0,
            1,
            2,
            0,
            2,
            3,
            // Back
            4,
            5,
            6,
            4,
            6,
            7,
            // Top
            8,
            9,
            10,
            8,
            10,
            11,
            // Bottom
            12,
            13,
            14,
            12,
            14,
            15,
            // Right
            16,
            17,
            18,
            16,
            18,
            19,
            // Left
            20,
            21,
            22,
            20,
            22,
            23,
        )

    /**
     * A unit ramp matching a ramp collider with half-extents 0.5: the solid lies under the slope that rises from the
     * low edge at -x (y = -0.5) to the high edge at +x (y = 0.5). Faces do not share vertices so normals stay flat.
     */
    fun generateWedgeMesh(): MeshData {
        val positions = ArrayList<Float>()
        val texCoords = ArrayList<Float>()
        val normals = ArrayList<Float>()
        val indices = ArrayList<Int>()

        fun addFace(
            corners: List<FloatArray>,
            normal: FloatArray,
        ) {
            val base = positions.size / 3
            corners.forEach { c ->
                positions.addAll(c.toList())
                normals.addAll(normal.toList())
                texCoords.addAll(listOf(c[0] + c[2] + 0.5f, c[1] + 0.5f))
            }
            // Fan-triangulate and orient each triangle so its geometric normal agrees with the face normal.
            for (i in 1 until corners.size - 1) {
                val a = corners[0]
                val b = corners[i]
                val c = corners[i + 1]
                val ab = floatArrayOf(b[0] - a[0], b[1] - a[1], b[2] - a[2])
                val ac = floatArrayOf(c[0] - a[0], c[1] - a[1], c[2] - a[2])
                val geometric =
                    floatArrayOf(
                        ab[1] * ac[2] - ab[2] * ac[1],
                        ab[2] * ac[0] - ab[0] * ac[2],
                        ab[0] * ac[1] - ab[1] * ac[0],
                    )
                val facing = geometric[0] * normal[0] + geometric[1] * normal[1] + geometric[2] * normal[2]
                if (facing >= 0f) {
                    indices.addAll(listOf(base, base + i, base + i + 1))
                } else {
                    indices.addAll(listOf(base, base + i + 1, base + i))
                }
            }
        }
        val h = 0.5f
        val slopeNormal = floatArrayOf(-SQRT_HALF, SQRT_HALF, 0f)
        addFace(
            listOf(floatArrayOf(-h, -h, -h), floatArrayOf(h, -h, -h), floatArrayOf(h, -h, h), floatArrayOf(-h, -h, h)),
            floatArrayOf(0f, -1f, 0f),
        )
        addFace(
            listOf(floatArrayOf(h, -h, -h), floatArrayOf(h, h, -h), floatArrayOf(h, h, h), floatArrayOf(h, -h, h)),
            floatArrayOf(1f, 0f, 0f),
        )
        addFace(listOf(floatArrayOf(-h, -h, -h), floatArrayOf(h, h, -h), floatArrayOf(h, h, h), floatArrayOf(-h, -h, h)), slopeNormal)
        addFace(listOf(floatArrayOf(-h, -h, -h), floatArrayOf(h, -h, -h), floatArrayOf(h, h, -h)), floatArrayOf(0f, 0f, -1f))
        addFace(listOf(floatArrayOf(-h, -h, h), floatArrayOf(h, -h, h), floatArrayOf(h, h, h)), floatArrayOf(0f, 0f, 1f))
        return MeshData(positions.toFloatArray(), texCoords.toFloatArray(), normals.toFloatArray(), indices.toIntArray())
    }

    private const val SQRT_HALF = 0.70710677f

    fun generateFloorMesh(size: Float): MeshData {
        val s = size / 2f
        val y = 0f // Flat on the ground

        // 4 Corners of a square
        val vertices =
            floatArrayOf(
                -s,
                y,
                -s, // Top Left
                -s,
                y,
                s, // Bottom Left
                s,
                y,
                s, // Bottom Right
                s,
                y,
                -s, // Top Right
            )

        // Two triangles make a square
        val indices =
            intArrayOf(
                0,
                1,
                2,
                2,
                3,
                0,
            )

        // NORMALS: Pointing straight UP (0, 1, 0) for lighting
        val normals =
            floatArrayOf(
                0f,
                1f,
                0f,
                0f,
                1f,
                0f,
                0f,
                1f,
                0f,
                0f,
                1f,
                0f,
            )

        // TEXTURE COORDS: Simple 0 to 1 mapping
        val texCoords =
            floatArrayOf(
                0f,
                0f,
                0f,
                1f,
                1f,
                1f,
                1f,
                0f,
            )

        // Note: Normals/TextureCoords omitted for simplicity, but needed for lighting later
        return MeshData(vertices, texCoords, normals, indices)
    }
}
