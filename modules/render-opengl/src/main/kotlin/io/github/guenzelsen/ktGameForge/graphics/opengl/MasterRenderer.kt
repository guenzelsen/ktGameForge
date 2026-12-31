package io.github.guenzelsen.ktGameForge.graphics.opengl

import io.github.guenzelsen.ktGameForge.data.Data
import io.github.guenzelsen.ktGameForge.graphics.DrawOrder
import io.github.guenzelsen.ktGameForge.graphics.SceneLighting
import io.github.guenzelsen.ktGameForge.graphics.port.RenderScene
import io.github.guenzelsen.ktGameForge.graphics.port.Renderable
import io.github.guenzelsen.ktGameForge.graphics.port.ShaderSourcePaths
import io.github.guenzelsen.ktGameForge.graphics.resource.AlphaMode
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshResource
import io.github.guenzelsen.ktGameForge.graphics.resource.SkyboxResource
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureResource
import io.github.guenzelsen.ktGameForge.math.Camera
import org.joml.FrustumIntersection
import org.joml.Matrix4f
import org.joml.Vector3f
import org.lwjgl.opengl.GL11.*
import org.lwjgl.opengl.GL30.*
import java.nio.file.Files
import java.nio.file.Path

/** Renders the scene, shadows, skybox, and selection outline. */
class MasterRenderer {
    companion object {
        private const val SCENE_VERTEX_SHADER = "vertex.vert"
        private const val SCENE_FRAGMENT_SHADER = "fragment.frag"

        /** Reloadable scene shader sources relative to the shader directory. */
        val SHADER_SOURCES = ShaderSourcePaths(SCENE_VERTEX_SHADER, SCENE_FRAGMENT_SHADER)
        private const val SHADOW_VERTEX_SHADER = "shadow.vert"
        private const val SHADOW_FRAGMENT_SHADER = "shadow.frag"
        private const val SKYBOX_VERTEX_SHADER = "skyVertex.vert"
        private const val SKYBOX_FRAGMENT_SHADER = "skyFragment.frag"
        private const val SELECTION_VERTEX_SHADER = "selection.vert"
        private const val SELECTION_FRAGMENT_SHADER = "selection.frag"
        private const val MAX_LIGHTS = SceneLighting.MAX_LIGHTS
        private const val MINIMUM_RENDER_DETERMINANT = SceneLighting.MINIMUM_RENDER_DETERMINANT
        private const val DIRECTIONAL_KIND = 0
        private const val POINT_KIND = 1
        private const val DEFAULT_SPECULAR = 0.3f
        private const val DEFAULT_SHININESS = 32f
        private const val NOT_MASKED = 0f
    }

    private var shader = createSceneShader(loadShader(SCENE_VERTEX_SHADER), loadShader(SCENE_FRAGMENT_SHADER))
    private val shadowShader =
        ShaderProgram(loadShader(SHADOW_VERTEX_SHADER), loadShader(SHADOW_FRAGMENT_SHADER)).also {
            it.createUniform(ShaderUniforms.MODEL)
            it.createUniform(ShaderUniforms.LIGHT_MATRIX)
            it.createUniform(ShaderUniforms.TEXTURE)
            it.createUniform(ShaderUniforms.OPACITY)
            it.createUniform(ShaderUniforms.ALPHA_CUTOFF)
        }
    private val shadowMap = ShadowMap()
    var shaderError: String? = null
        private set
    var culledObjects = 0
        private set
    var culling = true
    private val sceneTarget = SceneTarget()

    /** Sample counts up to the device limit. */
    val supportedSampleCounts: List<Int> = listOf(1) + listOf(2, 4).filter { it <= glGetInteger(GL_MAX_SAMPLES) }

    var sampleCount = 1
        set(value) {
            val count = supportedSampleCounts.last { it <= maxOf(value, 1) }
            sceneTarget.resample(count)
            field = count
        }

    /** Binds the scene target, lowering [sampleCount] if a new window size needs more memory than there is. */
    private fun bindSceneTarget(
        width: Int,
        height: Int,
    ) {
        while (true) {
            try {
                return sceneTarget.bind(width, height, sampleCount)
            } catch (error: IllegalStateException) {
                sampleCount = supportedSampleCounts.lastOrNull { it < sampleCount } ?: throw error
            }
        }
    }

    private fun createSceneShader(
        vertex: String,
        fragment: String,
    ): ShaderProgram {
        val candidate = ShaderProgram(vertex, fragment)
        try {
            listOf(
                ShaderUniforms.MODEL,
                ShaderUniforms.VIEW,
                ShaderUniforms.PROJECTION,
                ShaderUniforms.COLOR,
                ShaderUniforms.VIEW_POSITION,
                ShaderUniforms.SPECULAR,
                ShaderUniforms.SHININESS,
                ShaderUniforms.TEXTURE,
                ShaderUniforms.SHADOW,
                ShaderUniforms.LIGHT_COUNT,
                ShaderUniforms.SHADOW_LIGHT,
                ShaderUniforms.LIGHT_MATRIX,
                ShaderUniforms.SHADOW_BIAS,
                ShaderUniforms.FOG_ENABLED,
                ShaderUniforms.FOG_COLOR,
                ShaderUniforms.FOG_START,
                ShaderUniforms.FOG_END,
                ShaderUniforms.NORMAL_MAP,
                ShaderUniforms.HAS_NORMAL_MAP,
                ShaderUniforms.OPACITY,
                ShaderUniforms.ALPHA_CUTOFF,
                ShaderUniforms.BLENDED,
            ).forEach(candidate::createUniform)
            for (i in 0 until MAX_LIGHTS) {
                for (name in listOf(
                    ShaderUniforms.LIGHT_POSITION,
                    ShaderUniforms.LIGHT_COLOR,
                    ShaderUniforms.LIGHT_DIRECTION,
                    ShaderUniforms.LIGHT_RANGE,
                    ShaderUniforms.LIGHT_KIND,
                )) {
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
    fun reloadShaders(directory: Path): Boolean =
        reloadShaderSources(
            runCatching { Files.readString(directory.resolve(SCENE_VERTEX_SHADER)) },
            runCatching { Files.readString(directory.resolve(SCENE_FRAGMENT_SHADER)) },
        )

    /** Replaces the active shader program if both sources compile. */
    fun reloadShaderSources(
        vertex: Result<String>,
        fragment: Result<String>,
    ): Boolean =
        try {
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

    private val skyboxShader = ShaderProgram(loadShader(SKYBOX_VERTEX_SHADER), loadShader(SKYBOX_FRAGMENT_SHADER))
    private val selectionShader = ShaderProgram(loadShader(SELECTION_VERTEX_SHADER), loadShader(SELECTION_FRAGMENT_SHADER))
    private val cube = Mesh(Data.vertices, Data.textCoords, Data.normals, Data.indices)

    init {
        listOf(
            ShaderUniforms.MODEL,
            ShaderUniforms.VIEW,
            ShaderUniforms.PROJECTION,
            ShaderUniforms.OFFSET,
        ).forEach(selectionShader::createUniform)
        skyboxShader.createUniform(ShaderUniforms.VIEW)
        skyboxShader.createUniform(ShaderUniforms.PROJECTION)
        skyboxShader.createUniform(ShaderUniforms.SKYBOX)
    }

    /** Renders shadows, skybox, and visible meshes for one frame. Does nothing while the viewport is empty (minimized). */
    fun render(
        scene: RenderScene,
        camera: Camera,
    ) {
        val targetViewport = IntArray(4)
        glGetIntegerv(GL_VIEWPORT, targetViewport)
        if (targetViewport[2] == 0 || targetViewport[3] == 0) return
        val renderables = scene.renderables
        val lighting = SceneLighting.collect(scene, zZeroToOne = false)
        val lights = lighting.lights
        val shadowIndex = lighting.shadowIndex
        val lightMatrix = lighting.lightMatrix
        if (shadowIndex != SceneLighting.NO_SHADOW) {
            val framebuffer = glGetInteger(GL_FRAMEBUFFER_BINDING)
            try {
                shadowMap.bind(scene.settings.shadowResolution)
                shadowShader.bind()
                shadowShader.setUniform(ShaderUniforms.LIGHT_MATRIX, lightMatrix)
                shadowShader.setUniform(ShaderUniforms.TEXTURE, 0)
                renderables
                    .filter { !DrawOrder.isBlended(it) && kotlin.math.abs(it.model.determinant()) > MINIMUM_RENDER_DETERMINANT }
                    .forEach { draw ->
                        shadowShader.setUniform(ShaderUniforms.MODEL, draw.model)
                        val cutoff = maskCutoff(draw)
                        shadowShader.setUniform(ShaderUniforms.ALPHA_CUTOFF, cutoff)
                        if (cutoff > NOT_MASKED) {
                            shadowShader.setUniform(ShaderUniforms.OPACITY, draw.material!!.alpha.opacity)
                            draw.texture?.let(::texture)?.bind() ?: Texture.WHITE.bind()
                        }
                        mesh(draw.mesh).render()
                    }
            } finally {
                shadowShader.unbind()
                glBindFramebuffer(GL_FRAMEBUFFER, framebuffer)
                glViewport(targetViewport[0], targetViewport[1], targetViewport[2], targetViewport[3])
            }
        }
        val target = glGetInteger(GL_FRAMEBUFFER_BINDING)
        bindSceneTarget(targetViewport[2], targetViewport[3])
        // The clear colour and skybox are already sRGB encoded; only the lit meshes are encoded on write.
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

        glEnable(GL_FRAMEBUFFER_SRGB)
        shader.bind()

        shader.setUniform(ShaderUniforms.VIEW, camera.getViewMatrix())
        shader.setUniform(ShaderUniforms.PROJECTION, camera.getProjectionMatrix())
        shader.setUniform(ShaderUniforms.VIEW_POSITION, camera.position)
        shader.setUniform(ShaderUniforms.TEXTURE, 0)
        shader.setUniform(ShaderUniforms.SHADOW, 1)
        shader.setUniform(ShaderUniforms.NORMAL_MAP, 2)
        shader.setUniform(ShaderUniforms.LIGHT_COUNT, lights.size)
        shader.setUniform(ShaderUniforms.SHADOW_LIGHT, shadowIndex)
        shader.setUniform(ShaderUniforms.LIGHT_MATRIX, lightMatrix)
        shader.setUniform(ShaderUniforms.SHADOW_BIAS, scene.settings.shadowBias)
        val fogColor = scene.settings.fogColor
        shader.setUniform(ShaderUniforms.FOG_ENABLED, if (scene.settings.fogEnabled) 1 else 0)
        shader.setUniform(ShaderUniforms.FOG_COLOR, Vector3f(fogColor[0], fogColor[1], fogColor[2]))
        shader.setUniform(ShaderUniforms.FOG_START, scene.settings.fogStart)
        shader.setUniform(ShaderUniforms.FOG_END, scene.settings.fogEnd)
        glActiveTexture(GL_TEXTURE1)
        glBindTexture(GL_TEXTURE_2D, shadowMap.texture)
        glActiveTexture(GL_TEXTURE0)
        lights.forEachIndexed { i, light ->
            shader.setUniform("${ShaderUniforms.LIGHT_POSITION}[$i]", light.position)
            shader.setUniform("${ShaderUniforms.LIGHT_DIRECTION}[$i]", light.direction)
            shader.setUniform("${ShaderUniforms.LIGHT_COLOR}[$i]", light.color)
            shader.setUniform("${ShaderUniforms.LIGHT_RANGE}[$i]", light.range)
            shader.setUniform("${ShaderUniforms.LIGHT_KIND}[$i]", if (light.directional) DIRECTIONAL_KIND else POINT_KIND)
        }
        val frustum = FrustumIntersection(Matrix4f(camera.getProjectionMatrix()).mul(camera.getViewMatrix()))
        culledObjects = 0
        var blending = false
        for (draw in DrawOrder.sort(renderables, camera.position)) {
            if (culling && !frustum.testAab(draw.bounds.min, draw.bounds.max)) {
                culledObjects++
                continue
            }
            if (!blending && DrawOrder.isBlended(draw)) {
                blending = true
                glEnable(GL_BLEND)
                // The target's alpha stays 1: the editor and game image are composited by ImGui.
                glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ZERO, GL_ONE)
                glDepthMask(false)
            }
            renderMesh(draw, shader)
        }
        if (blending) {
            glDisable(GL_BLEND)
            glDepthMask(true)
        }

        shader.unbind()
        sceneTarget.present(target, targetViewport)
    }

    /** Draws a selection outline around an object. */
    fun outline(
        objects: List<Renderable>,
        camera: Camera,
    ) {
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
        objects.forEach { renderMesh(it, selectionShader) }
        glColorMask(true, true, true, true)
        glStencilFunc(GL_NOTEQUAL, 1, 0xff)
        glStencilMask(0)
        for (dx in -1..1) {
            for (dy in -1..1) {
                if (dx == 0 && dy == 0) continue
                selectionShader.setUniform(ShaderUniforms.OFFSET, Vector3f(dx * 4f / viewport[2], dy * 4f / viewport[3], 0f))
                objects.forEach { renderMesh(it, selectionShader) }
            }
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
        sceneTarget.close()
        shadowMap.close()
        shadowShader.cleanup()
        selectionShader.cleanup()
        cube.close()
        shader.cleanup()
        skyboxShader.cleanup()
    }

    private fun mesh(resource: MeshResource): Mesh = resource as? Mesh ?: error("Mesh belongs to a different graphics backend")

    private fun skybox(resource: SkyboxResource): Skybox = resource as? Skybox ?: error("Skybox belongs to a different graphics backend")

    private fun texture(resource: TextureResource): Texture = resource as? Texture ?: error("Texture belongs to a different graphics backend")

    private fun renderMesh(
        draw: Renderable,
        program: ShaderProgram,
    ) {
        if (kotlin.math.abs(draw.model.determinant()) < MINIMUM_RENDER_DETERMINANT) return
        val geometry = mesh(draw.mesh)
        program.setUniform(ShaderUniforms.MODEL, draw.model)
        val material = draw.material
        program.setUniform(ShaderUniforms.COLOR, material?.tint ?: geometry.color)
        program.setUniform(ShaderUniforms.SPECULAR, material?.specular ?: DEFAULT_SPECULAR)
        program.setUniform(ShaderUniforms.SHININESS, material?.shininess ?: DEFAULT_SHININESS)
        val diffuse = draw.texture?.let(::texture) ?: Texture.WHITE
        diffuse.bind()
        diffuse.decodeSrgb(true)
        val normalMap = draw.normalTexture?.let(::texture)
        program.setUniform(ShaderUniforms.HAS_NORMAL_MAP, if (normalMap != null) 1 else 0)
        if (normalMap != null) {
            glActiveTexture(GL_TEXTURE2)
            glBindTexture(GL_TEXTURE_2D, normalMap.id)
            glActiveTexture(GL_TEXTURE0)
        }
        program.setUniform(ShaderUniforms.OPACITY, material?.alpha?.opacity ?: 1f)
        program.setUniform(ShaderUniforms.ALPHA_CUTOFF, maskCutoff(draw))
        program.setUniform(ShaderUniforms.BLENDED, if (DrawOrder.isBlended(draw)) 1 else 0)
        geometry.render()
        diffuse.decodeSrgb(false)
    }

    /** The cutoff of a masked draw, or [NOT_MASKED]. */
    private fun maskCutoff(draw: Renderable): Float =
        draw.material
            ?.alpha
            ?.takeIf { it.mode == AlphaMode.MASK }
            ?.cutoff ?: NOT_MASKED
}
