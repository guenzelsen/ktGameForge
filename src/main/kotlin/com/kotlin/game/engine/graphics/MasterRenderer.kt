package com.kotlin.game.engine.graphics

import com.kotlin.game.engine.core.Window
import com.kotlin.game.engine.data.Data
import org.joml.Vector3f
import org.joml.Matrix4f
import org.joml.FrustumIntersection
import com.kotlin.game.engine.scene.*
import org.lwjgl.opengl.GL30.*
import java.nio.file.Path
import java.nio.file.Files
import kotlin.math.pow
import org.lwjgl.opengl.GL11.*

class MasterRenderer(private val window: Window) {

    private var shader = createSceneShader(loadShader("vertex.vert"), loadShader("fragment.frag"))
    private val shadowShader = ShaderProgram(loadShader("shadow.vert"), loadShader("shadow.frag")).also {
        it.createUniform("uModel"); it.createUniform("uLightMatrix")
    }
    private val shadowMap = ShadowMap()
    var shaderError: String? = null
        private set
    var culledObjects = 0
        private set
    var culling = true
    private fun createSceneShader(vertex: String, fragment: String): ShaderProgram {
        val candidate = ShaderProgram(vertex, fragment)
        try {
            listOf("uModel", "uView", "uProjection", "uColor", "uViewPos", "uSpecular", "uShininess", "texture1", "uShadow", "uLightCount", "uShadowLight", "uLightMatrix", "uShadowBias").forEach(candidate::createUniform)
            for (i in 0..7) for (name in listOf("uLightPosition", "uLightColor", "uLightDirection", "uLightRange", "uLightKind")) candidate.createUniform("$name[$i]")
            return candidate
        } catch (e: Exception) { candidate.cleanup(); throw e }
    }
    fun reloadShaders(directory: Path): Boolean = reloadShaderSources(
        runCatching { Files.readString(directory.resolve("vertex.vert")) },
        runCatching { Files.readString(directory.resolve("fragment.frag")) })

    fun reloadShaderSources(vertex: Result<String>, fragment: Result<String>): Boolean {
        return try {
            val candidate = createSceneShader(vertex.getOrThrow(), fragment.getOrThrow())
            val previous = shader; shader = candidate; previous.cleanup(); shaderError = null; true
        } catch (e: Exception) { shaderError = e.message; false }
    }
    private val skyboxShader = ShaderProgram(loadShader("skyVertex.vert"), loadShader("skyFragment.frag"))
    private val selectionShader = ShaderProgram(loadShader("selection.vert"), loadShader("selection.frag"))
    private val cube = Mesh(Data.vertices, Data.textCoords, Data.normals, Data.indices)
    init {
        listOf("uModel", "uView", "uProjection", "uOffset").forEach(selectionShader::createUniform)
        // Skybox
        skyboxShader.createUniform("uView")
        skyboxShader.createUniform("uProjection")
        skyboxShader.createUniform("skybox")
    }

    private fun linear(value: Float) = if (value <= 0.04045f) value / 12.92f else ((value + 0.055f) / 1.055f).pow(2.4f)

    fun render(scene: Scene, camera: Camera) {
        val objects = scene.objects()
        val lights = objects.mapNotNull { obj -> obj.component<Light>()?.takeIf { kotlin.math.abs(obj.transform.getWorldMatrix().determinant()) > 1e-8f }?.let { obj to it.config } }.take(8)
        val shadowIndex = if (scene.settings.shadows) lights.indexOfFirst { it.second.lightKind == "directional" } else -1
        val lightMatrix = Matrix4f()
        if (shadowIndex >= 0) {
            val direction = lights[shadowIndex].first.transform.getWorldMatrix().transformDirection(Vector3f(0f, 0f, -1f)).normalize()
            val extent = scene.settings.shadowExtent
            val center = Vector3f(scene.settings.spawn[0], 0f, scene.settings.spawn[2])
            val eye = Vector3f(center).sub(Vector3f(direction).mul(extent * 2f))
            val up = if (kotlin.math.abs(direction.y) > 0.99f) Vector3f(0f, 0f, 1f) else Vector3f(0f, 1f, 0f)
            lightMatrix.setOrtho(-extent, extent, -extent, extent, 0.1f, extent * 4f).mul(Matrix4f().lookAt(eye, center, up))
            val framebuffer = glGetInteger(GL_FRAMEBUFFER_BINDING)
            val viewport = IntArray(4); glGetIntegerv(GL_VIEWPORT, viewport)
            try {
                shadowMap.bind(scene.settings.shadowResolution)
                shadowShader.bind(); shadowShader.setUniform("uLightMatrix", lightMatrix)
                objects.filter { it.mesh != null && it.component<MeshRenderer>() != null && kotlin.math.abs(it.transform.getWorldMatrix().determinant()) > 1e-8f }.forEach { obj ->
                    shadowShader.setUniform("uModel", obj.transform.getWorldMatrix()); obj.mesh!!.render()
                }
            } finally {
                shadowShader.unbind(); glBindFramebuffer(GL_FRAMEBUFFER, framebuffer)
                glViewport(viewport[0], viewport[1], viewport[2], viewport[3])
            }
        }
        // Shader writes sRGB to an ordinary LDR target; do not encode twice.
        glDisable(GL_FRAMEBUFFER_SRGB)
        // 1. Prepare Screen
        glClearColor(0.1f, 0.1f, 0.1f, 1.0f)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)

        // 2. Render Skybox (If it exists)
        scene.skybox?.let {
            val cullingWasEnabled = glIsEnabled(GL_CULL_FACE)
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

            if (cullingWasEnabled) glEnable(GL_CULL_FACE) else glDisable(GL_CULL_FACE)
            glDepthFunc(GL_LESS)
            glDepthMask(true)
        }

        // 3. Render Objects
        shader.bind()

        // Update Global Uniforms (Camera, Light)
        shader.setUniform("uView", camera.getViewMatrix())
        shader.setUniform("uProjection", camera.getProjectionMatrix())
        shader.setUniform("uViewPos", camera.position)
        shader.setUniform("texture1", 0); shader.setUniform("uShadow", 1)
        shader.setUniform("uLightCount", lights.size)
        shader.setUniform("uShadowLight", shadowIndex)
        shader.setUniform("uLightMatrix", lightMatrix)
        shader.setUniform("uShadowBias", scene.settings.shadowBias)
        glActiveTexture(GL_TEXTURE1); glBindTexture(GL_TEXTURE_2D, shadowMap.texture); glActiveTexture(GL_TEXTURE0)
        lights.forEachIndexed { i, (obj, light) ->
            shader.setUniform("uLightPosition[$i]", obj.transform.getWorldMatrix().getTranslation(Vector3f()))
            shader.setUniform("uLightDirection[$i]", obj.transform.getWorldMatrix().transformDirection(Vector3f(0f, 0f, -1f)).normalize())
            shader.setUniform("uLightColor[$i]", Vector3f(linear(light.color[0]), linear(light.color[1]), linear(light.color[2])).mul(light.intensity))
            shader.setUniform("uLightRange[$i]", light.range)
            shader.setUniform("uLightKind[$i]", if (light.lightKind == "directional") 0 else 1)
        }
        val frustum = FrustumIntersection(Matrix4f(camera.getProjectionMatrix()).mul(camera.getViewMatrix()))
        culledObjects = 0
        for (obj in objects) {
            if (obj.mesh == null || obj.component<MeshRenderer>() == null) continue
            val bounds = obj.ownBounds()!!
            if (culling && !frustum.testAab(bounds.min, bounds.max)) { culledObjects++; continue }
            obj.renderMesh(shader)
        }

        shader.unbind()
    }

    fun outline(obj: GameObject, camera: Camera) {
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
        shadowMap.close()
        shadowShader.cleanup()
        selectionShader.cleanup()
        cube.cleanup()
        shader.cleanup()
        skyboxShader.cleanup()
    }
}
