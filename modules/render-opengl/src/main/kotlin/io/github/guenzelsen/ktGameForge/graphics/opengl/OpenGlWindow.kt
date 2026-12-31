package io.github.guenzelsen.ktGameForge.graphics.opengl

import io.github.guenzelsen.ktGameForge.platform.api.WindowPort
import io.github.guenzelsen.ktGameForge.platform.glfw.GlfwFullscreen
import org.lwjgl.glfw.Callbacks
import org.lwjgl.glfw.GLFW
import org.lwjgl.glfw.GLFW.glfwGetTime
import org.lwjgl.glfw.GLFW.glfwSetWindowTitle
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL11.glViewport
import org.lwjgl.system.MemoryUtil

/** Owns the GLFW window and OpenGL context. */
class OpenGlWindow(
    private val title: String,
    width: Int,
    height: Int,
) : WindowPort {
    val handle: Long
    private val fullscreen: GlfwFullscreen

    /** Content scale of the monitor currently containing this window. */
    val contentScale: Float
        get() {
            val x = floatArrayOf(1f)
            val y = floatArrayOf(1f)
            GLFW.glfwGetWindowContentScale(handle, x, y)
            return maxOf(x[0], y[0]).coerceAtLeast(1f)
        }

    init {
        if (!GLFW.glfwInit()) throw IllegalStateException("Unable to initialize GLFW")

        GLFW.glfwDefaultWindowHints()
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE)
        GLFW.glfwWindowHint(GLFW.GLFW_RESIZABLE, GLFW.GLFW_TRUE)

        handle = GLFW.glfwCreateWindow(width, height, title, MemoryUtil.NULL, MemoryUtil.NULL)
        if (handle == MemoryUtil.NULL) throw RuntimeException("Failed to create the GLFW window")

        GLFW.glfwMakeContextCurrent(handle)
        GLFW.glfwSwapInterval(1)
        fullscreen = GlfwFullscreen(handle)
        GLFW.glfwShowWindow(handle)

        // Critical: Connect OpenGL to the driver
        GL.createCapabilities()

        GL11.glEnable(GL11.GL_DEPTH_TEST)
    }

    /** Registers a callback for framebuffer size changes. */
    override fun onResize(action: (width: Int, height: Int) -> Unit) {
        GLFW.glfwSetFramebufferSizeCallback(handle) { _, w, h ->
            glViewport(0, 0, w, h)
            action(w, h)
        }
    }

    /** Reports whether the window was asked to close. */
    override fun shouldClose(): Boolean = GLFW.glfwWindowShouldClose(handle)

    /** Requests window shutdown. */
    override fun requestClose() {
        GLFW.glfwSetWindowShouldClose(handle, true)
    }

    /** Cancels a close request while the editor asks about unsaved work. */
    override fun cancelClose() {
        GLFW.glfwSetWindowShouldClose(handle, false)
    }

    /** Swaps the OpenGL window buffers. */
    override fun present() = GLFW.glfwSwapBuffers(handle)

    /** Processes GLFW events after presentation. */
    override fun pollEvents() = GLFW.glfwPollEvents()

    override fun setVsync(enabled: Boolean) = GLFW.glfwSwapInterval(if (enabled) 1 else 0)

    override fun setFullscreen(enabled: Boolean) = fullscreen.set(enabled)

    private var frameCount = 0
    private var timer = 0.0

    /** Updates the title with the measured frame rate. */
    override fun updateTitleWithFPS() {
        val currentTime = glfwGetTime()
        frameCount++
        if (currentTime - timer >= 1.0) {
            glfwSetWindowTitle(handle, "$title | FPS: $frameCount")
            frameCount = 0
            timer = currentTime
        }
    }

    /** Releases resources owned by this instance. */
    override fun close() {
        Callbacks.glfwFreeCallbacks(handle)
        GLFW.glfwDestroyWindow(handle)
        GLFW.glfwTerminate()
    }
}
