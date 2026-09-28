package com.kotlin.game.engine.graphics.opengl

import com.kotlin.game.engine.core.port.MeshResource
import com.kotlin.game.engine.core.port.TextureResource
import com.kotlin.game.engine.data.Data
import com.kotlin.game.engine.graphics.Camera
import org.joml.Vector3f
import org.joml.Matrix4f
import org.joml.FrustumIntersection
import com.kotlin.game.engine.scene.*
import org.lwjgl.opengl.GL30.*
import java.nio.file.Path
import java.nio.file.Files
import kotlin.math.pow
import org.lwjgl.opengl.GL11.*

/** Renders the scene, shadows, skybox, and selection outline. */
class MasterRenderer {
    private companion object {
        const val SCENE_VERTEX_SHADER = "vertex.vert"
        const val SCENE_FRAGMENT_SHADER = "fragment.frag"
        const val SHADOW_VERTEX_SHADER = "shadow.vert"
        const val SHADOW_FRAGMENT_SHADER = "shadow.frag"
        const val SKYBOX_VERTEX_SHADER = "skyVertex.vert"
        const val SKYBOX_FRAGMENT_SHADER = "skyFragment.frag"
        const val SELECTION_VERTEX_SHADER = "selection.vert"
        const val SELECTION_FRAGMENT_SHADER = "selection.frag"
        const val MAX_LIGHTS = 8
        const val MINIMUM_RENDER_DETERMINANT = 1e-8f
        const val DEFAULT_SPECULAR = 0.3f
        const val DEFAULT_SHININESS = 32f
    }

    private var shader = createSceneShader(loadShader(SCENE_VERTEX_SHADER), loadShader(SCENE_FRAGMENT_SHADER))
    private val shadowShader = ShaderProgram(loadShader(SHADOW_VERTEX_SHADER), loadShader(SHADOW_FRAGMENT_SHADER)).also {
        it.createUniform(ShaderUniforms.MODEL)
        it.createUniform(ShaderUniforms.LIGHT_MATRIX)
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
            listOf(ShaderUniforms.MODEL, ShaderUniforms.VIEW, ShaderUniforms.PROJECTION, ShaderUniforms.COLOR, ShaderUniforms.VIEW_POSITION, ShaderUniforms.SPECULAR, ShaderUniforms.SHININESS, ShaderUniforms.TEXTURE, ShaderUniforms.SHADOW, ShaderUniforms.LIGHT_COUNT, ShaderUniforms.SHADOW_LIGHT, ShaderUniforms.LIGHT_MATRIX, ShaderUniforms.SHADOW_BIAS).forEach(candidate::createUniform)
            for (i in 0 until MAX_LIGHTS) {
                for (name in listOf(ShaderUniforms.LIGHT_POSITION, ShaderUniforms.LIGHT_COLOR, ShaderUniforms.LIGHT_DIRECTION, ShaderUniforms.LIGHT_RANGE, ShaderUniforms.LIGHT_KIND)) {
                    candidate.createUniform("$name[$i]")
                }
            }
            return candidate
        } catch (error: Exception) {
            candidate.cleanup()
            throw error
        }
    }
    /** Reloads shader files from a directory. */
    fun reloadShaders(directory: Path): Boolean = reloadShaderSources(
        runCatching { Files.readString(directory.resolve(SCENE_VERTEX_SHADER)) },
        runCatching { Files.readString(directory.resolve(SCENE_FRAGMENT_SHADER)) })

    /** Replaces the active shader program if both sources compile. */
    fun reloadShaderSources(vertex: Result<String>, fragment: Result<String>): Boolean {
        return try {
            val candidate = createSceneShader(vertex.getOrThrow(), fragment.getOrThrow())
            val previous = shader
            shader = candidate
            previous.cleanup()
            shaderError = null
            true
        } catch (error: Exception) {
            shaderError = error.message
            false
        }
    }
    private val skyboxShader = ShaderProgram(loadShader(SKYBOX_VERTEX_SHADER), loadShader(SKYBOX_FRAGMENT_SHADER))
    private val selectionShader = ShaderProgram(loadShader(SELECTION_VERTEX_SHADER), loadShader(SELECTION_FRAGMENT_SHADER))
    private val cube = Mesh(Data.vertices, Data.textCoords, Data.normals, Data.indices)
    init {
        listOf(ShaderUniforms.MODEL, ShaderUniforms.VIEW, ShaderUniforms.PROJECTION, ShaderUniforms.OFFSET).forEach(selectionShader::createUniform)
        skyboxShader.createUniform(ShaderUniforms.VIEW)
        skyboxShader.createUniform(ShaderUniforms.PROJECTION)
        skyboxShader.createUniform(ShaderUniforms.SKYBOX)
    }

    private fun linear(value: Float) = if (value <= 0.04045f) value / 12.92f else ((value + 0.055f) / 1.055f).pow(2.4f)

    /** Renders shadows, skybox, and visible meshes for one frame. */
    fun render(scene: Scene, camera: Camera) {
        val objects = scene.objects()
        val lights = objects.mapNotNull { obj -> obj.component<Light>()?.takeIf { kotlin.math.abs(obj.transform.getWorldMatrix().determinant()) > MINIMUM_RENDER_DETERMINANT }?.let { obj to it.config } }.take(MAX_LIGHTS)
        val shadowIndex = if (scene.settings.shadows) lights.indexOfFirst { it.second.lightKind == LightKinds.DIRECTIONAL } else -1
        val lightMatrix = Matrix4f()
        if (shadowIndex >= 0) {
            val direction = lights[shadowIndex].first.transform.getWorldMatrix().transformDirection(Vector3f(0f, 0f, -1f)).normalize()
            val extent = scene.settings.shadowExtent
            val center = Vector3f(scene.settings.spawn[0], 0f, scene.settings.spawn[2])
            val eye = Vector3f(center).sub(Vector3f(direction).mul(extent * 2f))
            val up = if (kotlin.math.abs(direction.y) > 0.99f) Vector3f(0f, 0f, 1f) else Vector3f(0f, 1f, 0f)
            lightMatrix.setOrtho(-extent, extent, -extent, extent, 0.1f, extent * 4f).mul(Matrix4f().lookAt(eye, center, up))
            val framebuffer = glGetInteger(GL_FRAMEBUFFER_BINDING)
            val viewport = IntArray(4)
            glGetIntegerv(GL_VIEWPORT, viewport)
            try {
                shadowMap.bind(scene.settings.shadowResolution)
                shadowShader.bind()
                shadowShader.setUniform(ShaderUniforms.LIGHT_MATRIX, lightMatrix)
                objects.filter { it.mesh != null && it.component<MeshRenderer>() != null && kotlin.math.abs(it.transform.getWorldMatrix().determinant()) > MINIMUM_RENDER_DETERMINANT }.forEach { obj ->
                    shadowShader.setUniform(ShaderUniforms.MODEL, obj.transform.getWorldMatrix())
                    mesh(obj.mesh!!).render()
                }
            } finally {
                shadowShader.unbind()
                glBindFramebuffer(GL_FRAMEBUFFER, framebuffer)
                glViewport(viewport[0], viewport[1], viewport[2], viewport[3])
            }
        }
        // Shader writes sRGB to an ordinary LDR target; do not encode twice.
        glDisable(GL_FRAMEBUFFER_SRGB)
        glClearColor(0.1f, 0.1f, 0.1f, 1.0f)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)

        scene.skybox?.let {
            val cullingWasEnabled = glIsEnabled(GL_CULL_FACE)
            glDepthMask(false)
            glDepthFunc(GL_LEQUAL)
            glDisable(GL_CULL_FACE)

            skyboxShader.bind()
            skyboxShader.setUniform(ShaderUniforms.PROJECTION, camera.getProjectionMatrix())

            // The skybox shader discards camera translation.
            skyboxShader.setUniform(ShaderUniforms.VIEW, camera.getViewMatrix())

            skybox(it).bind()
            cube.render()

            skyboxShader.unbind()

            if (cullingWasEnabled) glEnable(GL_CULL_FACE) else glDisable(GL_CULL_FACE)
            glDepthFunc(GL_LESS)
            glDepthMask(true)
        }

        shader.bind()

        shader.setUniform(ShaderUniforms.VIEW, camera.getViewMatrix())
        shader.setUniform(ShaderUniforms.PROJECTION, camera.getProjectionMatrix())
        shader.setUniform(ShaderUniforms.VIEW_POSITION, camera.position)
        shader.setUniform(ShaderUniforms.TEXTURE, 0)
        shader.setUniform(ShaderUniforms.SHADOW, 1)
        shader.setUniform(ShaderUniforms.LIGHT_COUNT, lights.size)
        shader.setUniform(ShaderUniforms.SHADOW_LIGHT, shadowIndex)
        shader.setUniform(ShaderUniforms.LIGHT_MATRIX, lightMatrix)
        shader.setUniform(ShaderUniforms.SHADOW_BIAS, scene.settings.shadowBias)
        glActiveTexture(GL_TEXTURE1)
        glBindTexture(GL_TEXTURE_2D, shadowMap.texture)
        glActiveTexture(GL_TEXTURE0)
        lights.forEachIndexed { i, (obj, light) ->
            shader.setUniform("${ShaderUniforms.LIGHT_POSITION}[$i]", obj.transform.getWorldMatrix().getTranslation(Vector3f()))
            shader.setUniform("${ShaderUniforms.LIGHT_DIRECTION}[$i]", obj.transform.getWorldMatrix().transformDirection(Vector3f(0f, 0f, -1f)).normalize())
            shader.setUniform("${ShaderUniforms.LIGHT_COLOR}[$i]", Vector3f(linear(light.color[0]), linear(light.color[1]), linear(light.color[2])).mul(light.intensity))
            shader.setUniform("${ShaderUniforms.LIGHT_RANGE}[$i]", light.range)
            shader.setUniform("${ShaderUniforms.LIGHT_KIND}[$i]", if (light.lightKind == LightKinds.DIRECTIONAL) 0 else 1)
        }
        val frustum = FrustumIntersection(Matrix4f(camera.getProjectionMatrix()).mul(camera.getViewMatrix()))
        culledObjects = 0
        for (obj in objects) {
            if (obj.mesh == null || obj.component<MeshRenderer>() == null) continue
            val bounds = obj.ownBounds()!!
            if (culling && !frustum.testAab(bounds.min, bounds.max)) { culledObjects++; continue }
            renderMesh(obj, shader)
        }

        shader.unbind()
    }

    /** Draws a selection outline around an object. */
    fun outline(obj: GameObject, camera: Camera) {
        selectionShader.bind()
        selectionShader.setUniform(ShaderUniforms.VIEW, camera.getViewMatrix())
        selectionShader.setUniform(ShaderUniforms.PROJECTION, camera.getProjectionMatrix())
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
        selectionShader.setUniform(ShaderUniforms.OFFSET, Vector3f())
        renderRecursive(obj, selectionShader)
        glColorMask(true, true, true, true)
        glStencilFunc(GL_NOTEQUAL, 1, 0xff)
        glStencilMask(0)
        for (dx in -1..1) for (dy in -1..1) {
            if (dx == 0 && dy == 0) continue
            selectionShader.setUniform(ShaderUniforms.OFFSET, Vector3f(dx * 4f / viewport[2], dy * 4f / viewport[3], 0f))
            renderRecursive(obj, selectionShader)
        }
        glStencilMask(0xff)
        glStencilOp(GL_KEEP, GL_KEEP, GL_KEEP)
        glDisable(GL_STENCIL_TEST)
        glDepthMask(true)
        glEnable(GL_DEPTH_TEST)
        selectionShader.unbind()
    }

    /** Releases resources owned by this instance. */
    fun cleanup() {
        shadowMap.close()
        shadowShader.cleanup()
        selectionShader.cleanup()
        cube.close()
        shader.cleanup()
        skyboxShader.cleanup()
    }

    private fun mesh(resource: MeshResource): Mesh =
        resource as? Mesh ?: error("Mesh belongs to a different graphics backend")

    private fun skybox(resource: com.kotlin.game.engine.core.port.SkyboxResource): Skybox =
        resource as? Skybox ?: error("Skybox belongs to a different graphics backend")

    private fun texture(resource: TextureResource): Texture =
        resource as? Texture ?: error("Texture belongs to a different graphics backend")

    private fun renderMesh(obj: GameObject, program: ShaderProgram) {
        val model = obj.transform.getWorldMatrix()
        if (kotlin.math.abs(model.determinant()) < MINIMUM_RENDER_DETERMINANT) return
        val geometry = obj.mesh ?: return
        program.setUniform(ShaderUniforms.MODEL, model)
        val material = obj.component<MeshRenderer>()?.config
        program.setUniform(ShaderUniforms.COLOR, material?.color?.let { Vector3f(it[0], it[1], it[2]) } ?: geometry.color)
        program.setUniform(ShaderUniforms.SPECULAR, material?.specular ?: DEFAULT_SPECULAR)
        program.setUniform(ShaderUniforms.SHININESS, material?.shininess ?: DEFAULT_SHININESS)
        obj.texture?.let(::texture)?.bind() ?: Texture.WHITE.bind()
        mesh(geometry).render()
    }

    private fun renderRecursive(obj: GameObject, program: ShaderProgram) {
        renderMesh(obj, program)
        obj.children.forEach { renderRecursive(it, program) }
    }

}
