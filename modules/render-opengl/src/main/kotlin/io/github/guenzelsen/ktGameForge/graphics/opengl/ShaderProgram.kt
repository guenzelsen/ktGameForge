package io.github.guenzelsen.ktGameForge.graphics.opengl

import org.joml.Matrix4f
import org.joml.Vector3f
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL20
import org.lwjgl.system.MemoryUtil
import java.nio.FloatBuffer

/** Compiles and manages an OpenGL shader program. */
class ShaderProgram(
    vertexSource: String,
    fragmentSource: String,
) {
    val programId: Int
    private val uniforms = HashMap<String, Int>()
    private val matrixBuffer: FloatBuffer = MemoryUtil.memAllocFloat(16)

    init {
        var vertexId = 0
        var fragmentId = 0
        var program = 0
        try {
            vertexId = compileShader(GL20.GL_VERTEX_SHADER, vertexSource)
            fragmentId = compileShader(GL20.GL_FRAGMENT_SHADER, fragmentSource)
            program = GL20.glCreateProgram()
            GL20.glAttachShader(program, vertexId)
            GL20.glAttachShader(program, fragmentId)
            GL20.glLinkProgram(program)
            check(GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) != GL11.GL_FALSE) {
                "Link Error: " + GL20.glGetProgramInfoLog(program)
            }
            programId = program
        } catch (error: Throwable) {
            if (program != 0) GL20.glDeleteProgram(program)
            MemoryUtil.memFree(matrixBuffer)
            throw error
        } finally {
            if (vertexId != 0) GL20.glDeleteShader(vertexId)
            if (fragmentId != 0) GL20.glDeleteShader(fragmentId)
        }
    }

    /** Caches the location of a shader uniform. */
    fun createUniform(uniformName: String) {
        val uniformLocation = GL20.glGetUniformLocation(programId, uniformName)
        if (uniformLocation < 0) {
            throw RuntimeException("Could not find uniform: $uniformName")
        }
        uniforms[uniformName] = uniformLocation
    }

    /** Sets a cached shader uniform. */
    fun setUniform(
        uniformName: String,
        value: Float,
    ) {
        uniforms[uniformName]?.let { GL20.glUniform1f(it, value) }
    }

    /** Sets a cached shader uniform. */
    fun setUniform(
        uniformName: String,
        value: Int,
    ) {
        val location = uniforms[uniformName] ?: return
        GL20.glUniform1i(location, value)
    }

    /** Sets a cached shader uniform. */
    fun setUniform(
        uniformName: String,
        value: Vector3f,
    ) {
        val location = uniforms[uniformName] ?: return
        GL20.glUniform3f(location, value.x, value.y, value.z)
    }

    /** Sets a cached shader uniform. */
    fun setUniform(
        uniformName: String,
        value: Matrix4f,
    ) {
        val location = uniforms[uniformName] ?: return
        value.get(matrixBuffer)

        // Send to OpenGL
        GL20.glUniformMatrix4fv(location, false, matrixBuffer)
    }

    /** Activates this graphics resource for rendering. */
    fun bind() = GL20.glUseProgram(programId)

    /** Restores the default graphics binding. */
    fun unbind() = GL20.glUseProgram(0)

    /** Releases resources owned by this instance. */
    fun cleanup() {
        unbind()
        if (programId != 0) GL20.glDeleteProgram(programId)
        MemoryUtil.memFree(matrixBuffer)
    }

    private fun compileShader(
        type: Int,
        source: String,
    ): Int {
        val shaderId = GL20.glCreateShader(type)
        GL20.glShaderSource(shaderId, source)
        GL20.glCompileShader(shaderId)

        if (GL20.glGetShaderi(shaderId, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            val log = GL20.glGetShaderInfoLog(shaderId)
            GL20.glDeleteShader(shaderId)
            throw RuntimeException("Compile Error: $log")
        }
        return shaderId
    }
}

/** Loads shader source from the classpath. */
fun loadShader(fileName: String): String =
    object {}.javaClass.getResource("/shaders/$fileName")?.readText()
        ?: throw RuntimeException("Shader not found: $fileName")
