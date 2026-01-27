package com.kotlin.game.engine.input

import com.kotlin.game.engine.graphics.Camera
import org.lwjgl.glfw.GLFW
import org.lwjgl.system.MemoryStack

class Input(private val windowHandle: Long) {
    // Current Frame
    private val keys = BooleanArray(GLFW.GLFW_KEY_LAST + 1)
    private val buttons = BooleanArray(GLFW.GLFW_MOUSE_BUTTON_LAST + 1)

    // Previous Frame
    private val keysLast = BooleanArray(GLFW.GLFW_KEY_LAST + 1)
    private val buttonsLast = BooleanArray(GLFW.GLFW_MOUSE_BUTTON_LAST + 1)
    // Mouse
    private var lastMouseX = 0.0
    private var lastMouseY = 0.0
    private var firstMouse = true

    init {
        // Keyboard Callback
        GLFW.glfwSetKeyCallback(windowHandle) { _, key, _, action, _ ->
            if (key in keys.indices) {
                keys[key] = (action != GLFW.GLFW_RELEASE)
            }
        }
        // MouseButtonCallback
        GLFW.glfwSetMouseButtonCallback(windowHandle) { _, button, action, _ ->
            if (button in buttons.indices) {
                buttons[button] = (action != GLFW.GLFW_RELEASE)
            }
        }

        // Mouse
        GLFW.glfwSetCursorPosCallback(windowHandle) { _, xPosition, yPosition ->
            if (firstMouse) {
                lastMouseX = xPosition
                lastMouseY = yPosition
                firstMouse = false
            }
        }
    }

    fun update() {
        System.arraycopy(keys, 0, keysLast, 0, keysLast.size)
        System.arraycopy(buttons, 0, buttonsLast, 0, buttonsLast.size)
    }

    fun isKeyPressed(key: Int): Boolean =
        if (key in keys.indices) keys[key] else false

    fun isKeyJustPressed(key: Int): Boolean {
        return if (key in keys.indices) keys[key] && !keysLast[key] else false
    }

    fun isMouseButtonPressed(button: Int): Boolean =
        if (button in buttons.indices) buttons[button] else false

    fun isMouseButtonJustPressed(button: Int): Boolean {
        return if (button in buttons.indices) buttons[button] && !buttonsLast[button] else false
    }

    fun updateMouse(camera: Camera) {
        MemoryStack.stackPush().use { stack ->
            // We poll the mouse position manually for smooth movement
            val xBuffer = stack.mallocDouble(1)
            val yBuffer = stack.mallocDouble(1)

            GLFW.glfwGetCursorPos(windowHandle, xBuffer, yBuffer)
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

            // Send to com.kotlin.game.engine.graphics.Camera
            camera.rotate(xOffset.toFloat(), yOffset.toFloat())
        }
    }
}