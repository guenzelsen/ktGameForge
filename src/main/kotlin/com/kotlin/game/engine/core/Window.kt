package com.kotlin.game.engine.core

import org.lwjgl.glfw.GLFW
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL11
import org.lwjgl.system.MemoryUtil

class Window(
    val title: String,
    val width: Int,
    val height: Int,
) {
    var handle: Long = MemoryUtil.NULL
        private set

    fun init() {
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

        // Hide and Lock the Cursor
        GLFW.glfwSetInputMode(handle, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED)
    }

    fun shouldClose(): Boolean = GLFW.glfwWindowShouldClose(handle)

    fun update() {
        GLFW.glfwSwapBuffers(handle)
        GLFW.glfwPollEvents()
    }

    fun cleanup() {
        GLFW.glfwDestroyWindow(handle)
        GLFW.glfwTerminate()
    }
}