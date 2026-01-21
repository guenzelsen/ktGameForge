import org.joml.Matrix4f
import org.lwjgl.opengl.GL30.*
import org.lwjgl.system.MemoryStack

class ShaderProgram(
    vertexSource: String,
    fragmentSource: String,
) {
    val programId: Int
    private val uniforms = HashMap<String, Int>()

    init {
        val vertexId = compileShader(GL_VERTEX_SHADER, vertexSource)
        val fragmentId = compileShader(GL_FRAGMENT_SHADER, fragmentSource)

        programId = glCreateProgram()
        glAttachShader(programId, vertexId)
        glAttachShader(programId, fragmentId)
        glLinkProgram(programId)

        if (glGetProgrami(programId, GL_LINK_STATUS) == GL_FALSE) {
            throw RuntimeException("Link Error: " + glGetProgramInfoLog(programId))
        }

        // We can delete the individual shaders once linked
        glDeleteShader(vertexId)
        glDeleteShader(fragmentId)
    }

    fun createUniform(uniformName: String) {
        val uniformLocation = glGetUniformLocation(programId, uniformName)
        if (uniformLocation < 0) {
            throw RuntimeException("Could not find uniform: $uniformName")
        }
        uniforms[uniformName] = uniformLocation
    }

    fun setUniform(uniformName: String, value: Matrix4f) {
        // Use a "Stack" to safely push the matrix floats to native memory
        MemoryStack.stackPush().use { stack ->
            // Dump the matrix into a FloatBuffer
            val fb = stack.mallocFloat(16)
            value.get(fb)

            // Send to OpenGL
            glUniformMatrix4fv(uniforms[uniformName]!!, false, fb)
        }
    }

    fun setUniform(uniformName: String, value: Int) {
        glUniform1i(uniforms[uniformName]!!, value)
    }

    fun bind() = glUseProgram(programId)

    fun unbind() = glUseProgram(0)

    fun cleanup() {
        unbind()
        if (programId != 0) glDeleteProgram(programId)
    }

    private fun compileShader(
        type: Int,
        source: String,
    ): Int {
        val shaderId = glCreateShader(type)
        glShaderSource(shaderId, source)
        glCompileShader(shaderId)

        if (glGetShaderi(shaderId, GL_COMPILE_STATUS) == GL_FALSE) {
            throw RuntimeException("Compile Error: " + glGetShaderInfoLog(shaderId))
        }
        return shaderId
    }
}
