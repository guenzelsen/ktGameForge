package com.kotlin.game.engine

import org.lwjgl.glfw.GLFW.*
import org.lwjgl.system.MemoryStack

object Input {
    private val keys = BooleanArray(GLFW_KEY_LAST + 1)
    // Mouse
    private var lastMouseX = 0.0
    private var lastMouseY = 0.0
    private var firstMouse = true

    fun init(windowHandle: Long) {
        // Register the callback with GLFW
        glfwSetKeyCallback(windowHandle) { _, key, _, action, _ ->
            if (key in keys.indices) {
                keys[key] = (action != GLFW_RELEASE)
            }
        }
        // Mouse
        glfwSetCursorPosCallback(windowHandle) { _, xPosition, yPosition ->
            if (firstMouse) {
                lastMouseX = xPosition
                lastMouseY = yPosition
                firstMouse = false
            }
        }
    }

    fun isKeyPressed(key: Int): Boolean {
        return if (key in keys.indices) keys[key] else false
    }

    fun updateMouse(windowHandle: Long, camera: Camera) {
        MemoryStack.stackPush().use { stack ->
            // We poll the mouse position manually for smooth movement
            val xBuffer = stack.mallocDouble(1)
            val yBuffer = stack.mallocDouble(1)

            glfwGetCursorPos(windowHandle, xBuffer, yBuffer)
            val xpos = xBuffer.get(0)
            val ypos = yBuffer.get(0)

            if (firstMouse) {
                lastMouseX = xpos
                lastMouseY = ypos
                firstMouse = false
            }

            // Calculate offset
            val xOffset = xpos - lastMouseX
            val yOffset = ypos - lastMouseY

            lastMouseX = xpos
            lastMouseY = ypos

            // Send to com.kotlin.game.engine.Camera
            camera.rotate(xOffset.toFloat(), yOffset.toFloat())
        }
    }
}