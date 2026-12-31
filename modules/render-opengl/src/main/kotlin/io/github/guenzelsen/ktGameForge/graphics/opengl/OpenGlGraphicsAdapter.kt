package io.github.guenzelsen.ktGameForge.graphics.opengl

import io.github.guenzelsen.ktGameForge.graphics.port.GraphicsCapabilities
import io.github.guenzelsen.ktGameForge.graphics.port.GraphicsPort
import io.github.guenzelsen.ktGameForge.graphics.port.RenderScene
import io.github.guenzelsen.ktGameForge.graphics.port.Renderable
import io.github.guenzelsen.ktGameForge.graphics.port.ViewportSurface
import io.github.guenzelsen.ktGameForge.graphics.resource.MaterialAlpha
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshData
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshResource
import io.github.guenzelsen.ktGameForge.graphics.resource.SkyboxResource
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureFilter
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureResource
import io.github.guenzelsen.ktGameForge.math.Camera
import org.lwjgl.opengl.GL11
import org.lwjgl.stb.STBImageWrite
import org.lwjgl.system.MemoryUtil
import java.nio.file.Path

/** OpenGL implementation of the application's graphics port. Requires a current GL context. */
class OpenGlGraphicsAdapter : GraphicsPort {
    override val capabilities = GraphicsCapabilities.OPENGL
    private val renderer = MasterRenderer()
    private val gpuTimer = OpenGlGpuTimer()

    override var culling: Boolean
        get() = renderer.culling
        set(value) {
            renderer.culling = value
        }
    override val supportedSampleCounts: List<Int> get() = renderer.supportedSampleCounts
    override var sampleCount: Int
        get() = renderer.sampleCount
        set(value) {
            renderer.sampleCount = value
        }
    override val culledObjects: Int get() = renderer.culledObjects
    override val shaderError: String? get() = renderer.shaderError
    override val drawCalls: Int get() = RenderStats.drawCalls
    override val triangles: Int get() = RenderStats.triangles
    override val sceneShaderSources = MasterRenderer.SHADER_SOURCES
    override val gpuMilliseconds: Double? get() = gpuTimer.lastMilliseconds

    override fun beginFrame(
        width: Int,
        height: Int,
    ) {
        GL11.glViewport(0, 0, width, height)
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT or GL11.GL_DEPTH_BUFFER_BIT)
    }

    override fun resetStats() = RenderStats.reset()

    override fun render(
        scene: RenderScene,
        camera: Camera,
    ) {
        gpuTimer.begin()
        try {
            renderer.render(scene, camera)
        } finally {
            gpuTimer.end()
        }
    }

    override fun outline(
        objects: List<Renderable>,
        camera: Camera,
    ) = renderer.outline(objects, camera)

    override fun createViewport(): ViewportSurface = OpenGlViewportSurface()

    override fun createMesh(data: MeshData): MeshResource =
        Mesh(
            data.positions,
            data.texCoords,
            data.normals,
            data.indices,
            data.color,
            data.importedTexture,
            data.material?.normalTexture,
            data.material?.alpha ?: MaterialAlpha(),
        )

    override fun createTexture(filePath: String): TextureResource = Texture(filePath)

    override fun createTexture(
        filePath: String,
        filter: TextureFilter,
        usesAlpha: Boolean,
    ): TextureResource = Texture(filePath, filter, usesAlpha = usesAlpha)

    override fun createNormalMap(filePath: String): TextureResource = Texture(filePath, srgb = false)

    override fun createNormalMap(
        filePath: String,
        filter: TextureFilter,
    ): TextureResource = Texture(filePath, filter, srgb = false)

    override fun createSkybox(filePaths: List<String>): SkyboxResource = Skybox(filePaths)

    override fun reloadShaders(directory: Path): Boolean = renderer.reloadShaders(directory)

    override fun reloadShaderSources(
        vertex: Result<String>,
        fragment: Result<String>,
    ): Boolean = renderer.reloadShaderSources(vertex, fragment)

    override fun checkError() {
        check(GL11.glGetError() == GL11.GL_NO_ERROR) { "OpenGL error during smoke test" }
    }

    override fun deviceDescription(): String = "GPU: ${GL11.glGetString(GL11.GL_RENDERER)}; GL: ${GL11.glGetString(GL11.GL_VERSION)}"

    override fun screenshot(
        path: Path,
        width: Int,
        height: Int,
    ) {
        val pixels = MemoryUtil.memAlloc(width * height * RGBA_CHANNELS)
        try {
            GL11.glReadPixels(0, 0, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels)
            STBImageWrite.stbi_flip_vertically_on_write(true)
            check(STBImageWrite.stbi_write_png(path.toString(), width, height, RGBA_CHANNELS, pixels, width * RGBA_CHANNELS))
        } finally {
            STBImageWrite.stbi_flip_vertically_on_write(false)
            MemoryUtil.memFree(pixels)
        }
    }

    override fun close() {
        gpuTimer.close()
        renderer.cleanup()
        Texture.cleanup()
    }

    private companion object {
        const val RGBA_CHANNELS = 4
    }
}
