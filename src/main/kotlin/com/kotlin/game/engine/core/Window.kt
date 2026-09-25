package com.kotlin.game.engine.core

import org.lwjgl.glfw.GLFW
import org.lwjgl.glfw.GLFW.glfwGetTime
import org.lwjgl.glfw.GLFW.glfwSetWindowTitle
import org.lwjgl.glfw.Callbacks
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL11.glViewport
import org.lwjgl.system.MemoryUtil

class Window(
    private val title: String,
    width: Int,
    height: Int,
) {
    val handle: Long

    init {
        if (!GLFW.glfwInit()) throw IllegalStateException("Unable to initialize GLFW")

        GLFW.glfwDefaultWindowHints()
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE)
        GLFW.glfwWindowHint(GLFW.GLFW_RESIZABLE, GLFW.GLFW_TRUE)

        handle = GLFW.glfwCreateWindow(width, height, title, MemoryUtil.NULL, MemoryUtil.NULL)
        if (handle == MemoryUtil.NULL) throw RuntimeException("Failed to create the GLFW window")

        GLFW.glfwMakeContextCurrent(handle)
        GLFW.glfwSwapInterval(1) // Enable V-Sync
        GLFW.glfwShowWindow(handle)

        // Critical: Connect OpenGL to the driver
        GL.createCapabilities()

        GL11.glEnable(GL11.GL_DEPTH_TEST)
    }

    fun onResize(action: (width: Int, height: Int) -> Unit) {
        GLFW.glfwSetFramebufferSizeCallback(handle) { _, w, h ->
            glViewport(0, 0, w, h)
            action(w, h)
        }
    }

    fun shouldClose(): Boolean = GLFW.glfwWindowShouldClose(handle)

    fun requestClose() {
        GLFW.glfwSetWindowShouldClose(handle, true)
    }

    fun update() {
        GLFW.glfwSwapBuffers(handle)
        GLFW.glfwPollEvents()
    }

    private var frameCount = 0
    private var timer = 0.0

    fun updateTitleWithFPS() {
        val currentTime = glfwGetTime()
        frameCount++
        if (currentTime - timer >= 1.0) {
            glfwSetWindowTitle(handle, "$title | FPS: $frameCount")
            frameCount = 0
            timer = currentTime
        }
    }

    fun cleanup() {
        Callbacks.glfwFreeCallbacks(handle)
        GLFW.glfwDestroyWindow(handle)
        GLFW.glfwTerminate()
    }
}
