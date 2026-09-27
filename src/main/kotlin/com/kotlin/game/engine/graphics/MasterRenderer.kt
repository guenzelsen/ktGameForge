package com.kotlin.game.engine.graphics

import com.kotlin.game.engine.core.Window
import com.kotlin.game.engine.data.Data
import com.kotlin.game.engine.scene.Scene
import org.joml.Vector3f
import org.lwjgl.opengl.GL11.*

class MasterRenderer(private val window: Window) {

    // We move the Shader FROM Main TO here.
    private val shader = ShaderProgram(loadShader("vertex.vert"), loadShader("fragment.frag"))
    private val skyboxShader = ShaderProgram(loadShader("skyVertex.vert"), loadShader("skyFragment.frag"))
    private val selectionShader = ShaderProgram(loadShader("selection.vert"), loadShader("selection.frag"))
    private val cube = Mesh(Data.vertices, Data.textCoords, Data.normals, Data.indices)
    private val lightPos = Vector3f(10.0f, 20.0f, 2.0f)
    init {
        listOf("uModel", "uView", "uProjection", "uOffset").forEach(selectionShader::createUniform)
        // One-time OpenGL setup
        shader.createUniform("uModel")
        shader.createUniform("uView")
        shader.createUniform("uProjection")
        shader.createUniform("uColor")
        shader.createUniform("uLightPos")
        shader.createUniform("uViewPos")
        // Skybox
        skyboxShader.createUniform("uView")
        skyboxShader.createUniform("uProjection")
        skyboxShader.createUniform("skybox")
    }

    fun render(scene: Scene, camera: Camera) {
        // 1. Prepare Screen
        glClearColor(0.1f, 0.1f, 0.1f, 1.0f)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)

        // 2. Render Skybox (If it exists)
        scene.skybox?.let {
            glDepthMask(false)
            glDepthFunc(GL_LEQUAL)
            glDisable(GL_CULL_FACE)

            skyboxShader.bind()
            skyboxShader.setUniform("uProjection", camera.getProjectionMatrix())

            // Stripping translation is handled in Shader logic "mat4(mat3(uView))"
            // So just passing the normal view matrix is fine with that shader code!
            skyboxShader.setUniform("uView", camera.getViewMatrix())

            it.bind()
            cube.render()

            skyboxShader.unbind()

            glEnable(GL_CULL_FACE)
            glDepthFunc(GL_LESS)
            glDepthMask(true)
        }

        // 3. Render Objects
        shader.bind()

        // Update Global Uniforms (Camera, Light)
        shader.setUniform("uView", camera.getViewMatrix())
        shader.setUniform("uProjection", camera.getProjectionMatrix())
        shader.setUniform("uLightPos", lightPos)
        shader.setUniform("uViewPos", camera.position)

        // Render the Scene Graph
        for (obj in scene.gameObjects) {
            obj.render(shader)
        }

        shader.unbind()
    }

    fun outline(obj: com.kotlin.game.engine.scene.GameObject, camera: Camera) {
        selectionShader.bind()
        selectionShader.setUniform("uView", camera.getViewMatrix())
        selectionShader.setUniform("uProjection", camera.getProjectionMatrix())
        val viewport = IntArray(4)
        glGetIntegerv(GL_VIEWPORT, viewport)
        glDisable(GL_DEPTH_TEST)
        glDepthMask(false)
        glEnable(GL_STENCIL_TEST)
        glStencilMask(0xff)
        glClear(GL_STENCIL_BUFFER_BIT)
        glStencilFunc(GL_ALWAYS, 1, 0xff)
        glStencilOp(GL_KEEP, GL_KEEP, GL_REPLACE)
        glColorMask(false, false, false, false)
        selectionShader.setUniform("uOffset", Vector3f())
        obj.render(selectionShader)
        glColorMask(true, true, true, true)
        glStencilFunc(GL_NOTEQUAL, 1, 0xff)
        glStencilMask(0)
        for (dx in -1..1) for (dy in -1..1) {
            if (dx == 0 && dy == 0) continue
            selectionShader.setUniform("uOffset", Vector3f(dx * 4f / viewport[2], dy * 4f / viewport[3], 0f))
            obj.render(selectionShader)
        }
        glStencilMask(0xff)
        glStencilOp(GL_KEEP, GL_KEEP, GL_KEEP)
        glDisable(GL_STENCIL_TEST)
        glDepthMask(true)
        glEnable(GL_DEPTH_TEST)
        selectionShader.unbind()
    }

    fun cleanup() {
        selectionShader.cleanup()
        cube.cleanup()
        shader.cleanup()
        skyboxShader.cleanup()
    }
}
