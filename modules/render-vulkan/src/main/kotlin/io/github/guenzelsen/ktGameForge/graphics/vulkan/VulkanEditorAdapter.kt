package io.github.guenzelsen.ktGameForge.graphics.vulkan

import imgui.ImGui
import io.github.guenzelsen.ktGameForge.graphics.SceneLighting
import io.github.guenzelsen.ktGameForge.graphics.port.GraphicsCapabilities
import io.github.guenzelsen.ktGameForge.graphics.port.GraphicsPort
import io.github.guenzelsen.ktGameForge.graphics.port.GuiBackend
import io.github.guenzelsen.ktGameForge.graphics.port.RenderScene
import io.github.guenzelsen.ktGameForge.graphics.port.Renderable
import io.github.guenzelsen.ktGameForge.graphics.port.ShaderSourcePaths
import io.github.guenzelsen.ktGameForge.graphics.port.ViewportSurface
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshData
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshResource
import io.github.guenzelsen.ktGameForge.graphics.resource.SkyboxResource
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureFilter
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureResource
import io.github.guenzelsen.ktGameForge.math.Camera
import org.joml.Matrix4f
import org.joml.Vector3f
import org.lwjgl.glfw.GLFW
import org.lwjgl.vulkan.VK10
import java.nio.file.Files
import java.nio.file.Path
import java.util.IdentityHashMap

/**
 * Runs the shared editor or standalone game using one Vulkan device for scene images and ImGui.
 *
 * The scene always renders into an offscreen target. The editor shows it in its viewport panel; in game mode,
 * when no viewport is bound during [render], a window-sized target is drawn behind all ImGui windows.
 */
class VulkanEditorAdapter(
    private val window: VulkanWindow,
    private val exerciseResize: Boolean = false,
) : GraphicsPort,
    GuiBackend {
    private companion object {
        /** With resize exercise on, the window shrinks at frame 20 and is restored at frame 40, repeating every 40. */
        const val RESIZE_FRAME = 20
        const val RESIZE_PERIOD = 40
        const val RESIZE_PERCENT = 80

        /** Frames an asset preview may go undrawn before its GUI image registration is released. */
        const val STALE_PREVIEW_FRAMES = 120
        const val TRIANGLE_VERTICES = 3

        /** The skybox cube is twelve triangles. */
        const val SKYBOX_TRIANGLES = 12

        /** The outline draws the silhouette mask once and eight offset copies. */
        const val OUTLINE_PASSES = 9
        val CAPABILITIES =
            GraphicsCapabilities(
                shadows = true,
                selectionOutline = true,
                shaderReload = true,
                frustumCulling = true,
                fog = true,
            )

        /** GLSL sources compiled by shaderc on reload, relative to the shader directory. */
        val SHADER_SOURCES = ShaderSourcePaths("vulkan/scene.vert", "vulkan/scene.frag")
    }

    /** One texture's ImGui descriptor and the last frame serial that drew it. */
    private class Registration(
        val descriptor: Long,
        var lastUsedSerial: Long,
    )

    override val capabilities: GraphicsCapabilities = CAPABILITIES
    private val context = VulkanDeviceContext(window.handle)
    private var swapchain: VulkanEditorSwapchain? = null
    private var fallbackTexture: VulkanPrototypeTexture? = null
    private var pipeline: VulkanScenePipeline? = null
    private var frames: VulkanEditorFrames? = null
    private var guiRenderer: VulkanPrototypeImGui? = null
    private val releases = VulkanDeferredReleases()
    private val imageRegistrations = IdentityHashMap<VulkanPrototypeTexture, Registration>()
    private var viewportImageId = VK10.VK_NULL_HANDLE
    private var viewportWidth = 1
    private var viewportHeight = 1
    private var frame: VulkanSceneFrame? = null

    /** True once the editor bound its viewport this frame; otherwise [render] targets the whole window. */
    private var viewportBound = false

    /** True between the GUI frame start and presentation, when ImGui draw lists accept commands. */
    private var guiFrameOpen = false
    private var reloadError: String? = null
    private var swapchainDirty = false

    /** Set after a same-size recreation, so a surface that stays suboptimal is not rebuilt every frame. */
    private var suboptimalRecreated = false
    private var pendingScreenshot: Path? = null
    private var closed = false
    private var presentedFrames = 0
    private val originalWidth = intArrayOf(0)
    private val originalHeight = intArrayOf(0)
    private var drawCount = 0
    private var triangleCount = 0
    private var culledCount = 0
    private val viewport = EditorSurface()

    override var culling = true
    override val supportedSampleCounts: List<Int> get() = checkNotNull(pipeline).supportedSampleCounts
    override var sampleCount: Int
        get() = checkNotNull(pipeline).sampleCount
        set(value) = applySampleCount(value)
    override val culledObjects: Int get() = culledCount
    override val shaderError: String? get() = reloadError
    override val drawCalls: Int get() = drawCount
    override val triangles: Int get() = triangleCount
    override val sceneShaderSources = SHADER_SOURCES
    override val gpuMilliseconds: Double? get() = pipeline?.gpuMilliseconds

    init {
        try {
            GLFW.glfwGetWindowSize(window.handle, originalWidth, originalHeight)
            fallbackTexture = VulkanPrototypeTexture.white(context.device, context.physicalDevice, context.queue, context.queueFamily)
            createPresentation()
            window.onPresent(::present)
        } catch (error: Throwable) {
            close()
            throw error
        }
    }

    /** Initializes the ImGui Vulkan renderer after GuiSystem creates and styles the ImGui context. */
    override fun initialize() {
        val target = checkNotNull(pipeline)
        val current = checkNotNull(swapchain)
        val renderer =
            VulkanPrototypeImGui(
                context.device,
                context.physicalDevice,
                context.queue,
                context.queueFamily,
                window.handle,
                target.renderPassHandle,
                current.width,
                current.height,
                target.previewImageView,
                target.previewSampler,
                ownsContext = false,
                outputFormat = current.format,
                frameSlots = VulkanEditorFrames.FRAMES_IN_FLIGHT,
            )
        guiRenderer = renderer
        viewportImageId = renderer.previewImageId
    }

    override fun beginFrame() {
        ensurePresentation()
        releases.collect(checkNotNull(frames).completedSerial())
        evictStalePreviews()
        checkNotNull(guiRenderer).beginPlatformFrame()
        guiFrameOpen = true
    }

    /** ImGui.render has finished; Vulkan commands are recorded and submitted by WindowPort.present. */
    override fun render() {}

    override fun image(
        surface: ViewportSurface,
        width: Float,
        height: Float,
    ) {
        check(surface === viewport) { "Viewport belongs to another graphics backend." }
        ImGui.image(viewportImageId, width, height)
    }

    override fun image(
        texture: TextureResource,
        width: Float,
        height: Float,
    ) {
        val sampled = texture as? VulkanPrototypeTexture ?: error("Texture belongs to another graphics backend.")
        val serial = checkNotNull(frames).recordingSerial
        val registration =
            imageRegistrations[sampled] ?: registerImage(sampled.imageView, sampled.sampler)
                ?.let { Registration(it, serial) }
                ?.also { imageRegistrations[sampled] = it }
        if (registration == null) {
            // Every registration is drawn this frame; leave the space empty rather than failing the frame.
            ImGui.dummy(width, height)
            return
        }
        registration.lastUsedSerial = serial
        ImGui.image(registration.descriptor, width, height)
    }

    override fun beginFrame(
        width: Int,
        height: Int,
    ) {
        // The editor renders its scene target before this call; presentation begins after ImGui.render.
    }

    override fun resetStats() {
        drawCount = 0
        triangleCount = 0
        culledCount = 0
    }

    override fun render(
        scene: RenderScene,
        camera: Camera,
    ) {
        if (!viewportBound) showWindowTarget()
        val projection =
            Matrix4f().setPerspective(
                Math.toRadians(camera.fov.toDouble()).toFloat(),
                viewportWidth.toFloat() / viewportHeight,
                camera.zNear,
                camera.zFar,
                true,
            )
        projection.m11(-projection.m11())
        val view = camera.getViewMatrix()
        val viewProjection = Matrix4f(projection).mul(view)
        val skyViewProjection = Matrix4f(projection).mul(Matrix4f().set3x3(view))
        val collected = VulkanSceneDraws.collect(scene, viewProjection, culling, camera.position)
        val lighting = SceneLighting.collect(scene)
        val skybox = scene.skybox?.let { it as? VulkanSkybox ?: error("Skybox belongs to another graphics backend.") }
        val sceneFrame =
            VulkanSceneFrame(
                viewProjection,
                skyViewProjection,
                Vector3f(camera.position),
                lighting,
                scene.settings.shadowBias,
                scene.settings.shadowResolution,
                collected.draws,
                collected.shadowDraws,
                skybox,
                fog =
                    VulkanSceneFrame.Fog(
                        scene.settings.fogEnabled,
                        scene.settings.fogColor,
                        scene.settings.fogStart,
                        scene.settings.fogEnd,
                    ),
            )
        if (sceneFrame.castsShadows) {
            checkNotNull(pipeline).ensureShadowResolution(sceneFrame.shadowResolution)?.let { previous ->
                releases.retire(checkNotNull(frames).recordingSerial) { previous.close() }
            }
        }
        frame = sceneFrame
        // Shadow casters, skybox, and scene meshes all count as submitted draws.
        val shadowDraws = if (sceneFrame.castsShadows) collected.shadowDraws else emptyList()
        drawCount = collected.draws.size + shadowDraws.size + (if (skybox != null) 1 else 0)
        triangleCount = (collected.draws + shadowDraws).sumOf { it.mesh.vertexCount / TRIANGLE_VERTICES } +
            (if (skybox != null) SKYBOX_TRIANGLES else 0)
        culledCount = collected.frustumCulled
    }

    override fun outline(
        objects: List<Renderable>,
        camera: Camera,
    ) {
        val current = frame ?: return
        val outline = VulkanSceneDraws.outline(objects)
        frame = current.copy(outline = outline)
        drawCount += outline.size * OUTLINE_PASSES
        triangleCount += outline.sumOf { it.mesh.vertexCount / TRIANGLE_VERTICES } * OUTLINE_PASSES
    }

    /** Game mode: sizes the offscreen target to the framebuffer and draws it behind every ImGui window. */
    private fun showWindowTarget() {
        val width = intArrayOf(0)
        val height = intArrayOf(0)
        GLFW.glfwGetFramebufferSize(window.handle, width, height)
        if (width[0] == 0 || height[0] == 0) return
        ensureViewport(width[0], height[0])
        if (!guiFrameOpen) return
        val io = ImGui.getIO()
        ImGui.getBackgroundDrawList().addImage(viewportImageId, 0f, 0f, io.displaySizeX, io.displaySizeY)
    }

    override fun createViewport(): ViewportSurface = viewport

    override fun createMesh(data: MeshData): MeshResource = VulkanPrototypeMesh(context.device, context.physicalDevice, data)

    override fun createTexture(filePath: String): TextureResource = createSampledTexture(filePath, srgb = true)

    override fun createTexture(
        filePath: String,
        filter: TextureFilter,
        usesAlpha: Boolean,
    ): TextureResource = createSampledTexture(filePath, srgb = true, filter, usesAlpha)

    override fun createNormalMap(filePath: String): TextureResource = createSampledTexture(filePath, srgb = false)

    override fun createNormalMap(
        filePath: String,
        filter: TextureFilter,
    ): TextureResource = createSampledTexture(filePath, srgb = false, filter)

    private fun createSampledTexture(
        filePath: String,
        srgb: Boolean,
        filter: TextureFilter = TextureFilter.PIXELATED,
        usesAlpha: Boolean = false,
    ): TextureResource =
        VulkanPrototypeTexture
            .fromFile(context.device, context.physicalDevice, context.queue, context.queueFamily, filePath, srgb, filter, usesAlpha)
            .also { texture ->
                texture.beforeClose = {
                    imageRegistrations.remove(texture)?.let { registration ->
                        result(VK10.vkDeviceWaitIdle(context.device), "wait before retiring a preview image")
                        guiRenderer?.releaseImage(registration.descriptor)
                    }
                    pipeline?.retireTexture(texture)
                }
            }

    override fun createSkybox(filePaths: List<String>): SkyboxResource =
        VulkanSkybox(context.device, context.physicalDevice, context.queue, context.queueFamily, filePaths).also { skybox ->
            skybox.beforeClose = {
                result(VK10.vkDeviceWaitIdle(context.device), "wait before releasing a skybox")
                pipeline?.retireSkybox(skybox)
            }
        }

    override fun reloadShaders(directory: Path) =
        reloadShaderSources(
            runCatching { Files.readString(directory.resolve(SHADER_SOURCES.vertex)) },
            runCatching { Files.readString(directory.resolve(SHADER_SOURCES.fragment)) },
        )

    /** Compiles both sources with shaderc and swaps the scene pipeline; on failure the previous one stays active. */
    override fun reloadShaderSources(
        vertex: Result<String>,
        fragment: Result<String>,
    ): Boolean =
        try {
            val vertexSpirv = VulkanShaderCompiler.compile(vertex.getOrThrow(), VulkanShaderCompiler.Stage.VERTEX, SHADER_SOURCES.vertex)
            val fragmentSpirv =
                VulkanShaderCompiler.compile(
                    fragment.getOrThrow(),
                    VulkanShaderCompiler.Stage.FRAGMENT,
                    SHADER_SOURCES.fragment,
                )
            val target = checkNotNull(pipeline)
            val previous = target.replaceSceneShaders(vertexSpirv, fragmentSpirv)
            releases.retire(checkNotNull(frames).recordingSerial) { previous.forEach(target::destroyPipeline) }
            reloadError = null
            true
        } catch (error: Exception) {
            reloadError = error.message ?: error.toString()
            false
        }

    override fun checkError() = check(context.errorCount == 0) { "Vulkan validation reported ${context.errorCount} errors." }

    override fun deviceDescription(): String = "GPU: ${context.deviceName}; Vulkan graphics/present queue ${context.queueFamily}"

    override fun screenshot(
        path: Path,
        width: Int,
        height: Int,
    ) {
        pendingScreenshot = path
    }

    private fun createPresentation() {
        val current = VulkanEditorSwapchain(context, window.handle, window.vsync)
        try {
            val target =
                VulkanScenePipeline(
                    context.device,
                    context.physicalDevice,
                    context.queueFamily,
                    current.handle,
                    current.format,
                    viewportWidth,
                    viewportHeight,
                    checkNotNull(fallbackTexture),
                    current.width,
                    current.height,
                    VulkanEditorFrames.FRAMES_IN_FLIGHT,
                )
            val frameOwner =
                try {
                    VulkanEditorFrames(context.device, context.queue, context.queueFamily, current.handle)
                } catch (
                    error: Throwable,
                ) {
                    target.close()
                    throw error
                }
            swapchain = current
            pipeline = target
            frames = frameOwner
        } catch (error: Throwable) {
            current.close()
            throw error
        }
    }

    /** Recreates the swapchain when the framebuffer size changed or presentation reported it stale. */
    private fun ensurePresentation() {
        val width = intArrayOf(0)
        val height = intArrayOf(0)
        GLFW.glfwGetFramebufferSize(window.handle, width, height)
        if (width[0] == 0 || height[0] == 0) return
        val current = checkNotNull(swapchain)
        val sizeChanged = width[0] != current.requestedWidth || height[0] != current.requestedHeight
        val vsyncChanged = current.vsync != window.vsync
        if (!sizeChanged && !swapchainDirty && !vsyncChanged) return
        result(VK10.vkDeviceWaitIdle(context.device), "wait before recreating Vulkan swapchain")
        releases.flush()
        val replacement = VulkanEditorSwapchain(context, window.handle, window.vsync, current.handle)
        try {
            check(replacement.format == current.format) {
                "Vulkan surface format changed from ${current.format} to ${replacement.format}; restart the editor."
            }
            checkNotNull(pipeline).replaceSwapchain(replacement.handle, replacement.width, replacement.height)
            checkNotNull(frames).replaceSwapchain(replacement.handle)
        } catch (error: Throwable) {
            replacement.close()
            throw error
        }
        current.close()
        swapchain = replacement
        guiRenderer?.resize(replacement.width, replacement.height)
        swapchainDirty = false
        suboptimalRecreated = !sizeChanged && !vsyncChanged
        println("Vulkan editor swapchain recreated: ${replacement.width}x${replacement.height}")
    }

    /** Switches to the closest supported sample count. */
    private fun applySampleCount(requested: Int) {
        val target = checkNotNull(pipeline)
        val count = target.supportedSampleCounts.last { it <= maxOf(requested, 1) }
        if (count != target.sampleCount) rebuildScenePass { target.setSampleCount(count) }
    }

    /**
     * Runs [rebuild] on the idle device and re-registers the viewport image, which must not be in this frame's draw
     * lists yet.
     */
    private fun rebuildScenePass(rebuild: () -> Unit) {
        val target = checkNotNull(pipeline)
        result(VK10.vkDeviceWaitIdle(context.device), "wait before changing anti-aliasing")
        releases.flush()
        rebuild()
        // Drawn with the previous target, which no longer exists.
        frame = null
        val renderer = guiRenderer ?: return
        if (viewportImageId != renderer.previewImageId) renderer.releaseImage(viewportImageId)
        viewportImageId =
            checkNotNull(registerImage(target.previewImageView, target.previewSampler)) {
                "No GUI image registration is available for the editor viewport."
            }
    }

    /** Swaps in a new offscreen target; the old target and its GUI image are released once in-flight frames finish. */
    private fun ensureViewport(
        width: Int,
        height: Int,
    ) {
        if (width == viewportWidth && height == viewportHeight) return
        val target = checkNotNull(pipeline)
        val previous =
            try {
                target.resizeViewport(width, height)
            } catch (error: IllegalStateException) {
                recreateViewport(width, height, error)
                return
            }
        viewportWidth = width
        viewportHeight = height
        val renderer = guiRenderer
        val retiredImage = viewportImageId
        if (renderer != null) {
            viewportImageId =
                checkNotNull(registerImage(target.previewImageView, target.previewSampler)) {
                    "No GUI image registration is available for the editor viewport."
                }
        }
        releases.retire(checkNotNull(frames).recordingSerial) {
            if (renderer != null && retiredImage != renderer.previewImageId) renderer.releaseImage(retiredImage)
            previous.close()
        }
    }

    /**
     * Resizes the viewport after freeing the old one, with the largest sample count up to the current one that fits in
     * memory; throws [cause] if none does.
     */
    private fun recreateViewport(
        width: Int,
        height: Int,
        cause: IllegalStateException,
    ) {
        val target = checkNotNull(pipeline)
        for (count in target.supportedSampleCounts.filter { it <= target.sampleCount }.reversed()) {
            try {
                rebuildScenePass { target.recreateScenePass(count, width, height) }
                viewportWidth = width
                viewportHeight = height
                return
            } catch (error: IllegalStateException) {
                cause.addSuppressed(error)
            }
        }
        throw cause
    }

    /** Registers an ImGui image, reclaiming previews not drawn this frame when the pool is full; null if none can be freed. */
    private fun registerImage(
        imageView: Long,
        sampler: Long,
    ): Long? {
        val renderer = checkNotNull(guiRenderer)
        if (renderer.registrationsFull) {
            val serial = checkNotNull(frames).recordingSerial
            val idle = imageRegistrations.entries.filter { it.value.lastUsedSerial < serial }
            result(VK10.vkDeviceWaitIdle(context.device), "wait before reclaiming GUI image registrations")
            releases.flush()
            for (entry in idle) {
                imageRegistrations.remove(entry.key)
                renderer.releaseImage(entry.value.descriptor)
            }
            if (renderer.registrationsFull) return null
        }
        return renderer.registerImage(imageView, sampler)
    }

    /** Releases asset-preview registrations that have not been drawn recently. */
    private fun evictStalePreviews() {
        val renderer = guiRenderer ?: return
        val serial = checkNotNull(frames).recordingSerial
        val iterator = imageRegistrations.values.iterator()
        while (iterator.hasNext()) {
            val registration = iterator.next()
            if (registration.lastUsedSerial + STALE_PREVIEW_FRAMES >= serial) continue
            iterator.remove()
            releases.retire(registration.lastUsedSerial) { renderer.releaseImage(registration.descriptor) }
        }
    }

    private fun present() {
        if (closed) return
        // Taken even when nothing can be presented: a later frame may come after the scene's meshes were released.
        val sceneFrame = frame ?: emptyFrame()
        frame = null
        viewportBound = false
        guiFrameOpen = false
        val width = intArrayOf(0)
        val height = intArrayOf(0)
        GLFW.glfwGetFramebufferSize(window.handle, width, height)
        if (width[0] == 0 || height[0] == 0) return
        ensurePresentation()
        val target = checkNotNull(pipeline)
        val renderer = checkNotNull(guiRenderer)
        val currentFrames = checkNotNull(frames)
        val presentation = checkNotNull(swapchain)
        val screenshot = pendingScreenshot
        val canCaptureWindow = presentation.supportsCapture && VulkanFormats.isCapturable(presentation.format)
        val capture =
            if (screenshot != null && canCaptureWindow) {
                VulkanEditorCapture(
                    context.device,
                    context.physicalDevice,
                    presentation.format,
                    presentation.width,
                    presentation.height,
                )
            } else {
                null
            }
        try {
            var recorded = false
            val slot = currentFrames.currentSlot
            val outcome =
                currentFrames.present(beforeRecord = { releases.collect(currentFrames.completedSerial()) }) {
                    commandBuffer,
                    imageIndex,
                    stack,
                    ->
                    target.record(
                        commandBuffer,
                        imageIndex,
                        slot,
                        sceneFrame,
                        stack,
                        { commands, frameStack -> renderer.record(commands, frameStack, slot) },
                        capture?.let { imageCapture ->
                            { commands, image, frameStack -> imageCapture.record(commands, image, frameStack) }
                        },
                    )
                    recorded = true
                }
            when (outcome) {
                VulkanEditorFrames.Outcome.OUT_OF_DATE -> swapchainDirty = true
                VulkanEditorFrames.Outcome.SUBOPTIMAL -> if (!suboptimalRecreated) swapchainDirty = true
                VulkanEditorFrames.Outcome.CURRENT -> {}
            }
            if (screenshot != null && recorded) {
                result(VK10.vkDeviceWaitIdle(context.device), "wait for editor capture")
                println(
                    "Vulkan editor capture: swapchain ${presentation.width}x${presentation.height}, " +
                        "ImGui ${ImGui.getDrawData().displaySizeX}x${ImGui.getDrawData().displaySizeY}, " +
                        "framebuffer scale ${ImGui.getDrawData().framebufferScaleX}x${ImGui.getDrawData().framebufferScaleY}",
                )
                if (capture != null) {
                    capture.save(screenshot)
                } else {
                    VulkanPrototypeCapture.save(
                        context.device,
                        context.physicalDevice,
                        context.queue,
                        context.queueFamily,
                        target.previewImage,
                        target.sceneFormat,
                        target.viewportWidth,
                        target.viewportHeight,
                        screenshot,
                    )
                }
                pendingScreenshot = null
            }
        } finally {
            if (capture != null) {
                result(VK10.vkDeviceWaitIdle(context.device), "wait before releasing editor capture")
                capture.close()
            }
        }
        presentedFrames++
        if (exerciseResize && presentedFrames % RESIZE_PERIOD == RESIZE_FRAME) {
            GLFW.glfwSetWindowSize(
                window.handle,
                (originalWidth[0] * RESIZE_PERCENT / 100).coerceAtLeast(1),
                (originalHeight[0] * RESIZE_PERCENT / 100).coerceAtLeast(1),
            )
        }
        if (exerciseResize && presentedFrames % RESIZE_PERIOD == 0) {
            GLFW.glfwSetWindowSize(window.handle, originalWidth[0], originalHeight[0])
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        result(VK10.vkDeviceWaitIdle(context.device), "wait before closing Vulkan editor")
        releases.close()
        guiRenderer?.close()
        guiRenderer = null
        imageRegistrations.clear()
        frames?.close()
        frames = null
        pipeline?.close()
        pipeline = null
        swapchain?.close()
        swapchain = null
        fallbackTexture?.close()
        fallbackTexture = null
        context.close()
    }

    /** A frame with nothing to draw, for presentation before the first scene render. */
    private fun emptyFrame() =
        VulkanSceneFrame(
            Matrix4f(),
            Matrix4f(),
            Vector3f(),
            null,
            0f,
            0,
            emptyList(),
            emptyList(),
        )

    private fun result(
        code: Int,
        operation: String,
    ) {
        check(code == VK10.VK_SUCCESS) { "Could not $operation (VkResult $code)." }
    }

    private inner class EditorSurface : ViewportSurface {
        override fun bind(
            width: Int,
            height: Int,
        ) {
            viewportBound = true
            ensureViewport(width, height)
        }

        override fun unbind() {}

        override fun close() {
            result(VK10.vkDeviceWaitIdle(context.device), "wait before closing Vulkan viewport")
        }
    }
}
