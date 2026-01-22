package com.kotlin.game.engine.graphics

import org.joml.Matrix4f
import org.joml.Vector3f
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL20
import org.lwjgl.system.MemoryUtil
import java.nio.FloatBuffer

class ShaderProgram(
    vertexSource: String,
    fragmentSource: String,
) {
    val programId: Int
    private val uniforms = HashMap<String, Int>()
    private val matrixBuffer: FloatBuffer = MemoryUtil.memAllocFloat(16)

    init {
        val vertexId = compileShader(GL20.GL_VERTEX_SHADER, vertexSource)
        val fragmentId = compileShader(GL20.GL_FRAGMENT_SHADER, fragmentSource)

        programId = GL20.glCreateProgram()
        GL20.glAttachShader(programId, vertexId)
        GL20.glAttachShader(programId, fragmentId)
        GL20.glLinkProgram(programId)

        if (GL20.glGetProgrami(programId, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            throw RuntimeException("Link Error: " + GL20.glGetProgramInfoLog(programId))
        }

        // We can delete the individual shaders once linked
        GL20.glDeleteShader(vertexId)
        GL20.glDeleteShader(fragmentId)
    }

    fun createUniform(uniformName: String) {
        val uniformLocation = GL20.glGetUniformLocation(programId, uniformName)
        if (uniformLocation < 0) {
            throw RuntimeException("Could not find uniform: $uniformName")
        }
        uniforms[uniformName] = uniformLocation
    }

    fun setUniform(uniformName: String, value: Int) {
        val location = uniforms[uniformName] ?: return
        GL20.glUniform1i(location, value)
    }

    fun setUniform(uniformName: String, value: Vector3f) {
        val location = uniforms[uniformName] ?: return
        GL20.glUniform3f(location, value.x, value.y, value.z)
    }

    fun setUniform(uniformName: String, value: Matrix4f) {
        val location = uniforms[uniformName] ?: return
        value.get(matrixBuffer)

        // Send to OpenGL
        GL20.glUniformMatrix4fv(location, false, matrixBuffer)
    }

    fun bind() = GL20.glUseProgram(programId)

    fun unbind() = GL20.glUseProgram(0)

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
            throw RuntimeException("Compile Error: " + GL20.glGetShaderInfoLog(shaderId))
        }
        return shaderId
    }
}

fun loadShader(fileName: String): String {
    return object {}.javaClass.getResource("/shaders/$fileName")?.readText()
        ?: throw RuntimeException("Shader not found: $fileName")
}