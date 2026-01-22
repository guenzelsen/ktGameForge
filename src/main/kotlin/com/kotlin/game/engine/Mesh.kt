package com.kotlin.game.engine

import org.joml.Vector3f
import org.lwjgl.opengl.GL30.*

class Mesh(
    positions: FloatArray,
    textCoords: FloatArray,
    normals: FloatArray,
    indices: IntArray,
    val color: Vector3f = Vector3f(1.0f, 1.0f, 1.0f)
) {
    private val vaoId: Int
    private val posVboId: Int
    private val texVboId: Int
    private val normVboId: Int
    private val eboId: Int
    private val vertexCount: Int = indices.size

    init {
        vaoId = glGenVertexArrays()
        glBindVertexArray(vaoId)

        // 1. Position Buffer (VBO)
        posVboId = glGenBuffers()
        glBindBuffer(GL_ARRAY_BUFFER, posVboId)
        glBufferData(GL_ARRAY_BUFFER, positions, GL_STATIC_DRAW)
        glVertexAttribPointer(0, 3, GL_FLOAT, false, 0, 0)
        glEnableVertexAttribArray(0)

        // 2. com.kotlin.game.engine.Texture VBO (Location 1)
        texVboId = glGenBuffers()
        glBindBuffer(GL_ARRAY_BUFFER, texVboId)
        glBufferData(GL_ARRAY_BUFFER, textCoords, GL_STATIC_DRAW)
        // Size is "2" (u, v), not 3
        glVertexAttribPointer(1, 2, GL_FLOAT, false, 0, 0)
        glEnableVertexAttribArray(1)

        normVboId = glGenBuffers()
        glBindBuffer(GL_ARRAY_BUFFER, normVboId)
        glBufferData(GL_ARRAY_BUFFER, normals, GL_STATIC_DRAW)
        glVertexAttribPointer(2, 3, GL_FLOAT, false, 0, 0) // Size 3 (x,y,z)
        glEnableVertexAttribArray(2)

        // EBO
        eboId = glGenBuffers()
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, eboId)
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, indices, GL_STATIC_DRAW)

        // Unbind VBO/VAO (Do NOT unbind EBO while VAO is active!)
        glBindBuffer(GL_ARRAY_BUFFER, 0)
        glBindVertexArray(0)
    }

    fun render() {
        glBindVertexArray(vaoId)
        // New Draw Command: Uses indices to draw triangles
        glDrawElements(GL_TRIANGLES, vertexCount, GL_UNSIGNED_INT, 0)
        glBindVertexArray(0)
    }

    fun cleanup() {
        glDeleteBuffers(posVboId)
        glDeleteBuffers(eboId)
        glDeleteBuffers(texVboId)
        glDeleteVertexArrays(vaoId)
    }
}
