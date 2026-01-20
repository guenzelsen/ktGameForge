import org.lwjgl.opengl.GL30.*

class Mesh(
    positions: FloatArray,
    indices: IntArray,
) {
    private val vaoId: Int
    private val vboId: Int
    private val eboId: Int
    private val vertexCount: Int = indices.size

    init {
        vaoId = glGenVertexArrays()
        glBindVertexArray(vaoId)

        // 1. Position Buffer (VBO)
        vboId = glGenBuffers()
        glBindBuffer(GL_ARRAY_BUFFER, vboId)
        glBufferData(GL_ARRAY_BUFFER, positions, GL_STATIC_DRAW)

        // 2. Index Buffer (EBO) <--- New Section
        eboId = glGenBuffers()
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, eboId)
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, indices, GL_STATIC_DRAW)

        // 3. Attributes
        glVertexAttribPointer(0, 3, GL_FLOAT, false, 0, 0)
        glEnableVertexAttribArray(0)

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
        glDeleteBuffers(vboId)
        glDeleteBuffers(eboId) // <--- Cleanup
        glDeleteVertexArrays(vaoId)
    }
}
