package io.github.guenzelsen.ktGameForge.graphics.vulkan

import io.github.guenzelsen.ktGameForge.platform.api.WindowPort
import io.github.guenzelsen.ktGameForge.platform.glfw.GlfwFullscreen
import org.lwjgl.glfw.Callbacks
import org.lwjgl.glfw.GLFW
import org.lwjgl.glfw.GLFWVulkan
import org.lwjgl.system.MemoryUtil.NULL

/** Owns a GLFW window without an OpenGL context for a Vulkan presenter. */
class VulkanWindow(
    private val title: String,
    width: Int,
    height: Int,
    visible: Boolean = true,
) : WindowPort {
    val handle: Long

    /** Read by the swapchain owner, which rebuilds the swapchain when this changes. */
    var vsync = true
        private set
    private val fullscreen: GlfwFullscreen
    private var presentAction: (() -> Unit)? = null
    private var frameCount = 0
    private var timer = 0.0

    val contentScale: Float
        get() {
            val x = floatArrayOf(1f)
            val y = floatArrayOf(1f)
            GLFW.glfwGetWindowContentScale(handle, x, y)
            return maxOf(x[0], y[0]).coerceAtLeast(1f)
        }

    init {
        require(width > 0 && height > 0) { "Vulkan window dimensions must be positive." }
        check(GLFW.glfwInit()) { "GLFW initialization failed. Launch with --legacy for OpenGL." }
        var createdWindow = NULL
        try {
            check(GLFWVulkan.glfwVulkanSupported()) {
                "No Vulkan loader is available to GLFW. Install a Vulkan loader and driver, or launch with --legacy for OpenGL."
            }
            GLFW.glfwDefaultWindowHints()
            GLFW.glfwWindowHint(GLFW.GLFW_CLIENT_API, GLFW.GLFW_NO_API)
            GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, if (visible) GLFW.GLFW_TRUE else GLFW.GLFW_FALSE)
            GLFW.glfwWindowHint(GLFW.GLFW_RESIZABLE, GLFW.GLFW_TRUE)
            createdWindow = GLFW.glfwCreateWindow(width, height, title, NULL, NULL)
            check(createdWindow != NULL) { "Could not create a GLFW_NO_API window for Vulkan." }
            check(GLFW.glfwGetWindowAttrib(createdWindow, GLFW.GLFW_CLIENT_API) == GLFW.GLFW_NO_API) {
                "GLFW unexpectedly created a graphics context for the Vulkan window."
            }
            handle = createdWindow
            fullscreen = GlfwFullscreen(createdWindow)
        } catch (error: Throwable) {
            if (createdWindow != NULL) GLFW.glfwDestroyWindow(createdWindow)
            GLFW.glfwTerminate()
            throw error
        }
    }

    /** Registers a presentation callback owned by the Vulkan frame manager. */
    fun onPresent(action: () -> Unit) {
        presentAction = action
    }

    /** Registers framebuffer pixel-size changes, including a zero-sized minimized window. */
    override fun onResize(action: (width: Int, height: Int) -> Unit) {
        GLFW.glfwSetFramebufferSizeCallback(handle) { _, width, height -> action(width, height) }
    }

    override fun shouldClose(): Boolean = GLFW.glfwWindowShouldClose(handle)

    override fun requestClose() = GLFW.glfwSetWindowShouldClose(handle, true)

    override fun cancelClose() = GLFW.glfwSetWindowShouldClose(handle, false)

    override fun present() = checkNotNull(presentAction) { "Vulkan presentation is not configured." }.invoke()

    override fun pollEvents() = GLFW.glfwPollEvents()

    override fun setVsync(enabled: Boolean) {
        vsync = enabled
    }

    override fun setFullscreen(enabled: Boolean) = fullscreen.set(enabled)

    override fun updateTitleWithFPS() {
        val now = GLFW.glfwGetTime()
        frameCount++
        if (now - timer >= 1.0) {
            GLFW.glfwSetWindowTitle(handle, "$title | FPS: $frameCount")
            frameCount = 0
            timer = now
        }
    }

    override fun close() {
        Callbacks.glfwFreeCallbacks(handle)
        GLFW.glfwDestroyWindow(handle)
        GLFW.glfwTerminate()
    }
}
