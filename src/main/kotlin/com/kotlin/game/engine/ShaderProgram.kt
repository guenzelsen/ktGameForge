package com.kotlin.game.engine

import org.joml.Matrix4f
import org.joml.Vector3f
import org.lwjgl.opengl.GL30.*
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

    fun setUniform(uniformName: String, value: Int) {
        val location = uniforms[uniformName] ?: return
        glUniform1i(location, value)
    }

    fun setUniform(uniformName: String, value: Vector3f) {
        val location = uniforms[uniformName] ?: return
        glUniform3f(location, value.x, value.y, value.z)
    }

    fun setUniform(uniformName: String, value: Matrix4f) {
        val location = uniforms[uniformName] ?: return
        value.get(matrixBuffer)

        // Send to OpenGL
        glUniformMatrix4fv(location, false, matrixBuffer)
    }

    fun bind() = glUseProgram(programId)

    fun unbind() = glUseProgram(0)

    fun cleanup() {
        unbind()
        if (programId != 0) glDeleteProgram(programId)
        MemoryUtil.memFree(matrixBuffer)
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
