package io.github.guenzelsen.ktGameForge.graphics.opengl

import io.github.guenzelsen.ktGameForge.graphics.resource.MaterialAlpha
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshResource
import org.joml.Vector3f
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL15
import org.lwjgl.opengl.GL20
import org.lwjgl.opengl.GL30

/** Owns GPU buffers for indexed geometry. */
class Mesh(
    positions: FloatArray,
    texCoords: FloatArray,
    normals: FloatArray,
    indices: IntArray,
    override val color: Vector3f = Vector3f(1.0f, 1.0f, 1.0f),
    override val importedTexture: String? = null,
    override val importedNormalTexture: String? = null,
    override val importedAlpha: MaterialAlpha = MaterialAlpha(),
) : MeshResource {
    private val vaoId: Int
    private val posVboId: Int
    private val texVboId: Int
    private val normVboId: Int
    private val eboId: Int
    private val vertexCount: Int = indices.size
    override val min = Vector3f()
    override val max = Vector3f()

    init {
        vaoId = GL30.glGenVertexArrays()
        GL30.glBindVertexArray(vaoId)

        // 1. Position Buffer (VBO)
        posVboId = GL15.glGenBuffers()
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, posVboId)
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, positions, GL15.GL_STATIC_DRAW)
        GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, 0, 0)
        GL20.glEnableVertexAttribArray(0)

        // 2. Texture VBO (Location 1)
        texVboId = GL15.glGenBuffers()
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, texVboId)
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, texCoords, GL15.GL_STATIC_DRAW)
        // Size is "2" (u, v), not 3
        GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, 0, 0)
        GL20.glEnableVertexAttribArray(1)

        normVboId = GL15.glGenBuffers()
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, normVboId)
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, normals, GL15.GL_STATIC_DRAW)
        GL20.glVertexAttribPointer(2, 3, GL11.GL_FLOAT, false, 0, 0) // Size 3 (x,y,z)
        GL20.glEnableVertexAttribArray(2)

        // EBO
        eboId = GL15.glGenBuffers()
        GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, eboId)
        GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, indices, GL15.GL_STATIC_DRAW)

        // Unbind VBO/VAO (Do NOT unbind EBO while VAO is active!)
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0)
        GL30.glBindVertexArray(0)

        min.set(Float.POSITIVE_INFINITY)
        max.set(Float.NEGATIVE_INFINITY)

        // Loop through the positions array (stride of 3: x, y, z)
        for (i in positions.indices step 3) {
            val x = positions[i]
            val y = positions[i + 1]
            val z = positions[i + 2]

            if (x < min.x) min.x = x
            if (x > max.x) max.x = x

            if (y < min.y) min.y = y
            if (y > max.y) max.y = y

            if (z < min.z) min.z = z
            if (z > max.z) max.z = z
        }
    }

    /** Issues an indexed draw for this mesh. */
    fun render() {
        RenderStats.record(vertexCount)
        GL30.glBindVertexArray(vaoId)
        // New Draw Command: Uses indices to draw triangles
        GL11.glDrawElements(GL11.GL_TRIANGLES, vertexCount, GL11.GL_UNSIGNED_INT, 0)
        GL30.glBindVertexArray(0)
    }

    /** Releases resources owned by this instance. */
    override fun close() {
        GL15.glDeleteBuffers(posVboId)
        GL15.glDeleteBuffers(eboId)
        GL15.glDeleteBuffers(texVboId)
        GL15.glDeleteBuffers(normVboId)
        GL30.glDeleteVertexArrays(vaoId)
    }
}
