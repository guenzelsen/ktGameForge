package com.kotlin.game.engine

import org.lwjgl.glfw.GLFW.*
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL11.GL_DEPTH_TEST
import org.lwjgl.opengl.GL11.glEnable
import org.lwjgl.system.MemoryUtil.NULL

class Window(
    val title: String,
    val width: Int,
    val height: Int,
) {
    var handle: Long = NULL
        private set

    fun init() {
        if (!glfwInit()) throw IllegalStateException("Unable to initialize GLFW")

        glfwDefaultWindowHints()
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE)
        glfwWindowHint(GLFW_RESIZABLE, GLFW_TRUE)

        handle = glfwCreateWindow(width, height, title, NULL, NULL)
        if (handle == NULL) throw RuntimeException("Failed to create the GLFW window")

        glfwMakeContextCurrent(handle)
        glfwSwapInterval(1) // Enable V-Sync
        glfwShowWindow(handle)

        // Critical: Connect OpenGL to the driver
        GL.createCapabilities()

        glEnable(GL_DEPTH_TEST)

        // Hide and Lock the Cursor
        glfwSetInputMode(handle, GLFW_CURSOR, GLFW_CURSOR_DISABLED)
    }

    fun shouldClose(): Boolean = glfwWindowShouldClose(handle)

    fun update() {
        glfwSwapBuffers(handle)
        glfwPollEvents()
    }

    fun cleanup() {
        glfwDestroyWindow(handle)
        glfwTerminate()
    }
}
