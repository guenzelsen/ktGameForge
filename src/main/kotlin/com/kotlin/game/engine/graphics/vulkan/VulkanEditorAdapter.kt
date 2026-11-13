package com.kotlin.game.engine.graphics.vulkan

import com.kotlin.game.engine.core.port.GraphicsCapabilities
import com.kotlin.game.engine.core.port.GraphicsPort
import com.kotlin.game.engine.core.port.MeshResource
import com.kotlin.game.engine.core.port.SkyboxResource
import com.kotlin.game.engine.core.port.TextureResource
import com.kotlin.game.engine.core.port.ViewportSurface
import com.kotlin.game.engine.graphics.Camera
import com.kotlin.game.engine.graphics.MeshData
import com.kotlin.game.engine.gui.GuiBackend
import com.kotlin.game.engine.scene.GameObject
import com.kotlin.game.engine.scene.Scene
import imgui.ImGui
import org.joml.Matrix4f
import org.lwjgl.glfw.GLFW
import org.lwjgl.vulkan.VK10
import java.nio.file.Path
import java.util.IdentityHashMap

/** Runs the shared editor using one Vulkan device for scene images and ImGui. */
class VulkanEditorAdapter(private val window: VulkanWindow, private val exerciseResize: Boolean = false) : GraphicsPort, GuiBackend {
    private companion object {
        const val RESIZE_FRAME = 20
        const val RESTORE_FRAME = 40
        const val RESIZE_PERCENT = 80
        /** Frames an asset preview may go undrawn before its GUI image registration is released. */
        const val STALE_PREVIEW_FRAMES = 120
        val CAPABILITIES = GraphicsCapabilities(
            shadows = false,
            selectionOutline = false,
            shaderReload = false,
            frustumCulling = true,
        )
    }

    /** One texture's ImGui descriptor and the last frame serial that drew it. */
    private class Registration(val descriptor: Long, var lastUsedSerial: Long)

    override val capabilities: GraphicsCapabilities = CAPABILITIES
    private val context = VulkanDeviceContext(window.handle)
    private var swapchain: VulkanEditorSwapchain? = null
    private var fallbackTexture: VulkanPrototypeTexture? = null
    private var pipeline: VulkanPrototypePipeline? = null
    private var frames: VulkanEditorFrames? = null
    private var guiRenderer: VulkanPrototypeImGui? = null
    private val releases = VulkanDeferredReleases()
    private val imageRegistrations = IdentityHashMap<VulkanPrototypeTexture, Registration>()
    private var viewportImageId = VK10.VK_NULL_HANDLE
    private var viewportWidth = 1
    private var viewportHeight = 1
    private var viewProjection = Matrix4f()
    private var draws = emptyList<VulkanMeshDraw>()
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
    override val culledObjects: Int get() = culledCount
    override val shaderError: String? get() = null
    override val drawCalls: Int get() = drawCount
    override val triangles: Int get() = triangleCount

    init {
        try {
            GLFW.glfwGetWindowSize(window.handle, originalWidth, originalHeight)
            fallbackTexture = VulkanPrototypeTexture(context.device, context.physicalDevice, context.queue, context.queueFamily)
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
        val renderer = VulkanPrototypeImGui(context.device, context.physicalDevice, context.queue, context.queueFamily,
            window.handle, target.renderPassHandle, current.width, current.height,
            target.previewImageView, target.previewSampler, ownsContext = false,
            outputFormat = current.format, frameSlots = VulkanEditorFrames.FRAMES_IN_FLIGHT)
        guiRenderer = renderer
        viewportImageId = renderer.previewImageId
    }

    override fun beginFrame() {
        ensurePresentation()
        releases.collect(checkNotNull(frames).completedSerial())
        evictStalePreviews()
        checkNotNull(guiRenderer).beginPlatformFrame()
    }

    /** ImGui.render has finished; Vulkan commands are recorded and submitted by WindowPort.present. */
    override fun render() {}

    override fun image(surface: ViewportSurface, width: Float, height: Float) {
        check(surface === viewport) { "Viewport belongs to another graphics backend." }
        ImGui.image(viewportImageId, width, height)
    }

    override fun image(texture: TextureResource, width: Float, height: Float) {
        val sampled = texture as? VulkanPrototypeTexture ?: error("Texture belongs to another graphics backend.")
        val serial = checkNotNull(frames).recordingSerial
        val registration = imageRegistrations[sampled] ?: registerImage(sampled.imageView, sampled.sampler)
            ?.let { Registration(it, serial) }?.also { imageRegistrations[sampled] = it }
        if (registration == null) {
            // Every registration is drawn this frame; leave the space empty rather than failing the frame.
            ImGui.dummy(width, height)
            return
        }
        registration.lastUsedSerial = serial
        ImGui.image(registration.descriptor, width, height)
    }

    override fun beginFrame(width: Int, height: Int) {
        // The editor renders its scene target before this call; presentation begins after ImGui.render.
    }

    override fun resetStats() {
        drawCount = 0
        triangleCount = 0
        culledCount = 0
    }

    override fun render(scene: Scene, camera: Camera) {
        val projection = Matrix4f().setPerspective(Math.toRadians(camera.fov.toDouble()).toFloat(),
            viewportWidth.toFloat() / viewportHeight, camera.zNear, camera.zFar, true)
        projection.m11(-projection.m11())
        viewProjection = projection.mul(camera.getViewMatrix())
        val collected = VulkanSceneDraws.collect(scene, viewProjection, culling)
        draws = collected.draws
        drawCount = collected.draws.size
        triangleCount = collected.draws.sumOf { it.mesh.vertexCount / 3 }
        culledCount = collected.frustumCulled
    }

    override fun outline(obj: GameObject, camera: Camera) {}
    override fun createViewport(): ViewportSurface = viewport
    override fun createMesh(data: MeshData): MeshResource = VulkanPrototypeMesh(context.device, context.physicalDevice, data)

    override fun createTexture(filePath: String): TextureResource =
        VulkanPrototypeTexture.fromFile(context.device, context.physicalDevice, context.queue, context.queueFamily, filePath).also { texture ->
            texture.beforeClose = {
                imageRegistrations.remove(texture)?.let { registration ->
                    result(VK10.vkDeviceWaitIdle(context.device), "wait before retiring a preview image")
                    guiRenderer?.releaseImage(registration.descriptor)
                }
                pipeline?.retireTexture(texture)
            }
        }

    override fun createSkybox(filePaths: List<String>): SkyboxResource = object : SkyboxResource {
        override fun close() {}
    }

    override fun reloadShaders(directory: Path) = false
    override fun reloadShaderSources(vertex: Result<String>, fragment: Result<String>) = false
    override fun checkError() = check(context.errorCount == 0) { "Vulkan validation reported ${context.errorCount} errors." }
    override fun deviceDescription(): String = "GPU: ${context.deviceName}; Vulkan graphics/present queue ${context.queueFamily}"
    override fun screenshot(path: Path, width: Int, height: Int) {
        pendingScreenshot = path
    }

    private fun createPresentation() {
        val current = VulkanEditorSwapchain(context, window.handle)
        try {
            val target = VulkanPrototypePipeline(context.device, context.physicalDevice, current.handle, current.format,
                viewportWidth, viewportHeight, checkNotNull(fallbackTexture), current.width, current.height)
            val frameOwner = try { VulkanEditorFrames(context.device, context.queue, context.queueFamily, current.handle) }
                catch (error: Throwable) { target.close(); throw error }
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
        if (!sizeChanged && !swapchainDirty) return
        result(VK10.vkDeviceWaitIdle(context.device), "wait before recreating Vulkan swapchain")
        releases.flush()
        val replacement = VulkanEditorSwapchain(context, window.handle, current.handle)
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
        suboptimalRecreated = !sizeChanged
        println("Vulkan editor swapchain recreated: ${replacement.width}x${replacement.height}")
    }

    /** Swaps in a new offscreen target; the old target and its GUI image are released once in-flight frames finish. */
    private fun ensureViewport(width: Int, height: Int) {
        if (width == viewportWidth && height == viewportHeight) return
        val target = checkNotNull(pipeline)
        val previous = target.resizeViewport(width, height)
        viewportWidth = width
        viewportHeight = height
        val renderer = guiRenderer
        val retiredImage = viewportImageId
        if (renderer != null) {
            viewportImageId = checkNotNull(registerImage(target.previewImageView, target.previewSampler)) {
                "No GUI image registration is available for the editor viewport."
            }
        }
        releases.retire(checkNotNull(frames).recordingSerial) {
            if (renderer != null && retiredImage != renderer.previewImageId) renderer.releaseImage(retiredImage)
            previous.close()
        }
    }

    /** Registers an ImGui image, reclaiming previews not drawn this frame when the pool is full; null if none can be freed. */
    private fun registerImage(imageView: Long, sampler: Long): Long? {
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
        val capture = if (screenshot != null && canCaptureWindow) VulkanEditorCapture(context.device,
            context.physicalDevice, presentation.format, presentation.width, presentation.height) else null
        try {
            var recorded = false
            val slot = currentFrames.currentSlot
            val outcome = currentFrames.present(beforeRecord = { releases.collect(currentFrames.completedSerial()) }) {
                    commandBuffer, imageIndex, stack ->
                target.record(commandBuffer, imageIndex, viewProjection, stack, draws,
                    { commands, frameStack -> renderer.record(commands, frameStack, slot) },
                    capture?.let { imageCapture -> { commands, image, frameStack -> imageCapture.record(commands, image, frameStack) } })
                recorded = true
            }
            when (outcome) {
                VulkanEditorFrames.Outcome.OUT_OF_DATE -> swapchainDirty = true
                VulkanEditorFrames.Outcome.SUBOPTIMAL -> if (!suboptimalRecreated) swapchainDirty = true
                VulkanEditorFrames.Outcome.CURRENT -> {}
            }
            if (screenshot != null && recorded) {
                result(VK10.vkDeviceWaitIdle(context.device), "wait for editor capture")
                println("Vulkan editor capture: swapchain ${presentation.width}x${presentation.height}, " +
                    "ImGui ${ImGui.getDrawData().displaySizeX}x${ImGui.getDrawData().displaySizeY}, " +
                    "framebuffer scale ${ImGui.getDrawData().framebufferScaleX}x${ImGui.getDrawData().framebufferScaleY}")
                if (capture != null) capture.save(screenshot)
                else VulkanPrototypeCapture.save(context.device, context.physicalDevice, context.queue, context.queueFamily,
                    target.previewImage, target.sceneFormat, target.viewportWidth, target.viewportHeight, screenshot)
                pendingScreenshot = null
            }
        } finally {
            if (capture != null) {
                result(VK10.vkDeviceWaitIdle(context.device), "wait before releasing editor capture")
                capture.close()
            }
        }
        presentedFrames++
        if (exerciseResize && presentedFrames == RESIZE_FRAME) {
            GLFW.glfwSetWindowSize(window.handle,
                (originalWidth[0] * RESIZE_PERCENT / 100).coerceAtLeast(1),
                (originalHeight[0] * RESIZE_PERCENT / 100).coerceAtLeast(1))
        }
        if (exerciseResize && presentedFrames == RESTORE_FRAME) {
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

    private fun result(code: Int, operation: String) {
        check(code == VK10.VK_SUCCESS) { "Could not $operation (VkResult $code)." }
    }

    private inner class EditorSurface : ViewportSurface {
        override fun bind(width: Int, height: Int) = ensureViewport(width, height)
        override fun unbind() {}
        override fun close() { result(VK10.vkDeviceWaitIdle(context.device), "wait before closing Vulkan viewport") }
    }
}
