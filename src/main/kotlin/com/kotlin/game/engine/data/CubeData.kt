package com.kotlin.game.engine.data

object CubeData {
    // Cube Vertices (x, y, z)
    val vertices = floatArrayOf(
        // Front Face
        -0.5f,  0.5f,  0.5f, // 0 TL
        -0.5f, -0.5f,  0.5f, // 1 BL
         0.5f, -0.5f,  0.5f, // 2 BR
         0.5f,  0.5f,  0.5f, // 3 TR
        // Back Face
         0.5f,  0.5f, -0.5f, // 4 TL
         0.5f, -0.5f, -0.5f, // 5 BL
        -0.5f, -0.5f, -0.5f, // 6 BR
        -0.5f,  0.5f, -0.5f, // 7 TR
        // Top Face
        -0.5f,  0.5f, -0.5f, // 8 TL
        -0.5f,  0.5f,  0.5f, // 9 BL
         0.5f,  0.5f,  0.5f, // 10 BR
         0.5f,  0.5f, -0.5f, // 11 TR
        // Bottom Face
        -0.5f, -0.5f,  0.5f, // 12 TL
        -0.5f, -0.5f, -0.5f, // 13 BL
         0.5f, -0.5f, -0.5f, // 14 BR
         0.5f, -0.5f,  0.5f, // 15 TR
        // Right Face
         0.5f,  0.5f,  0.5f, // 16 TL
         0.5f, -0.5f,  0.5f, // 17 BL
         0.5f, -0.5f, -0.5f, // 18 BR
         0.5f,  0.5f, -0.5f, // 19 TR
        // Left Face
        -0.5f,  0.5f, -0.5f, // 20 TL
        -0.5f, -0.5f, -0.5f, // 21 BL
        -0.5f, -0.5f,  0.5f, // 22 BR
        -0.5f,  0.5f,  0.5f  // 23 TR
    )

    // com.kotlin.game.engine.graphics.Texture Coordinates (u, v)
    val textCoords = floatArrayOf(
        // Front
        0.0f, 1.0f,
        0.0f, 0.0f,
        1.0f, 0.0f,
        1.0f, 1.0f,
        // Back
        0.0f, 1.0f,
        0.0f, 0.0f,
        1.0f, 0.0f,
        1.0f, 1.0f,
        // Top
        0.0f, 1.0f,
        0.0f, 0.0f,
        1.0f, 0.0f,
        1.0f, 1.0f,
        // Bottom
        0.0f, 1.0f,
        0.0f, 0.0f,
        1.0f, 0.0f,
        1.0f, 1.0f,
        // Right
        0.0f, 1.0f,
        0.0f, 0.0f,
        1.0f, 0.0f,
        1.0f, 1.0f,
        // Left
        0.0f, 1.0f,
        0.0f, 0.0f,
        1.0f, 0.0f,
        1.0f, 1.0f
    )

    // Normals
    val normals = floatArrayOf(
        // Front Face (Normal points Z+)
        0.0f, 0.0f, 1.0f,  0.0f, 0.0f, 1.0f,  0.0f, 0.0f, 1.0f,  0.0f, 0.0f, 1.0f,
        // Back Face (Normal points Z-)
        0.0f, 0.0f, -1.0f, 0.0f, 0.0f, -1.0f, 0.0f, 0.0f, -1.0f, 0.0f, 0.0f, -1.0f,
        // Top Face (Normal points Y+)
        0.0f, 1.0f, 0.0f,  0.0f, 1.0f, 0.0f,  0.0f, 1.0f, 0.0f,  0.0f, 1.0f, 0.0f,
        // Bottom Face (Normal points Y-)
        0.0f, -1.0f, 0.0f, 0.0f, -1.0f, 0.0f, 0.0f, -1.0f, 0.0f, 0.0f, -1.0f, 0.0f,
        // Right Face (Normal points X+)
        1.0f, 0.0f, 0.0f,  1.0f, 0.0f, 0.0f,  1.0f, 0.0f, 0.0f,  1.0f, 0.0f, 0.0f,
        // Left Face (Normal points X-)
        -1.0f, 0.0f, 0.0f, -1.0f, 0.0f, 0.0f, -1.0f, 0.0f, 0.0f, -1.0f, 0.0f, 0.0f
    )

    // Indices
    val indices = intArrayOf(
        // Front
        0, 1, 2, 0, 2, 3,
        // Back
        4, 5, 6, 4, 6, 7,
        // Top
        8, 9, 10, 8, 10, 11,
        // Bottom
        12, 13, 14, 12, 14, 15,
        // Right
        16, 17, 18, 16, 18, 19,
        // Left
        20, 21, 22, 20, 22, 23
    )
}