package com.kotlin.game.engine.input

import com.kotlin.game.engine.graphics.Camera
import imgui.ImGui
import org.lwjgl.glfw.GLFW
import org.lwjgl.glfw.GLFW.GLFW_CURSOR
import org.lwjgl.glfw.GLFW.GLFW_CURSOR_DISABLED
import org.lwjgl.glfw.GLFW.GLFW_CURSOR_NORMAL
import org.lwjgl.glfw.GLFW.GLFW_KEY_TAB
import org.lwjgl.glfw.GLFW.GLFW_PRESS
import org.lwjgl.glfw.GLFW.GLFW_RELEASE
import org.lwjgl.glfw.GLFW.glfwSetCursorPosCallback
import org.lwjgl.glfw.GLFW.glfwSetInputMode
import org.lwjgl.glfw.GLFW.glfwSetKeyCallback
import org.lwjgl.glfw.GLFW.glfwSetMouseButtonCallback
import org.lwjgl.glfw.GLFW.glfwSetScrollCallback
import org.lwjgl.glfw.GLFWCursorPosCallback
import org.lwjgl.glfw.GLFWKeyCallback
import org.lwjgl.glfw.GLFWMouseButtonCallback
import org.lwjgl.glfw.GLFWScrollCallback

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

    var mouseX = 0.0
    var mouseY = 0.0
    var isCursorLocked = true
        private set

    // We need a reference to the previous callbacks (ImGui's)
    private var prevKeyCallback: GLFWKeyCallback? = null
    private var prevMouseCallback: GLFWMouseButtonCallback? = null
    private var prevScrollCallback: GLFWScrollCallback? = null
    private var prevCursorPosCallback: GLFWCursorPosCallback? = null

    init {
        // Start locked
        setCursorMode(true)

        // 1. KEYBOARD
        prevKeyCallback = glfwSetKeyCallback(windowHandle, null)
        glfwSetKeyCallback(windowHandle) { window, key, scancode, action, mods ->
            // Immediate Toggle (Hotfix for TAB)
            if (key == GLFW_KEY_TAB && action == GLFW_PRESS && !ImGui.getIO().wantCaptureKeyboard) {
                setCursorMode(!isCursorLocked)
            }

            if (key in keys.indices) {
                keys[key] = (action != GLFW_RELEASE)
            }
            prevKeyCallback?.invoke(window, key, scancode, action, mods)
        }

        // 2. MOUSE BUTTONS
        prevMouseCallback = glfwSetMouseButtonCallback(windowHandle, null)
        glfwSetMouseButtonCallback(windowHandle) { window, button, action, mods ->
            if (button in buttons.indices) {
                buttons[button] = (action != GLFW_RELEASE)
            }
            prevMouseCallback?.invoke(window, button, action, mods)
        }

        // 3. SCROLL
        prevScrollCallback = glfwSetScrollCallback(windowHandle, null)
        glfwSetScrollCallback(windowHandle) { window, xoffset, yoffset ->
            prevScrollCallback?.invoke(window, xoffset, yoffset)
        }

        // 4. MOUSE POSITION (The missing link!)
        prevCursorPosCallback = glfwSetCursorPosCallback(windowHandle, null)
        glfwSetCursorPosCallback(windowHandle) { window, x, y ->
            mouseX = x
            mouseY = y

            // Forward to ImGui so it knows where to hover!
            prevCursorPosCallback?.invoke(window, x, y)
        }
    }

    fun update() {
        System.arraycopy(keys, 0, keysLast, 0, keysLast.size)
        System.arraycopy(buttons, 0, buttonsLast, 0, buttonsLast.size)
    }

    fun isKeyPressed(key: Int, guiCaptures: Boolean = false): Boolean {
        if (guiCaptures) return false
        return if (key in keys.indices) keys[key] else false
    }

    fun isKeyJustPressed(key: Int, guiCaptures: Boolean = false): Boolean {
        if (guiCaptures) return false
        return if (key in keys.indices) keys[key] && !keysLast[key] else false
    }

    fun isMouseButtonPressed(button: Int, guiCaptures: Boolean = false): Boolean {
        if (guiCaptures) return false
        return if (button in buttons.indices) buttons[button] else false
    }

    fun isMouseButtonJustPressed(button: Int, guiCaptures: Boolean = false): Boolean {
        if (guiCaptures) return false
        return if (button in buttons.indices) buttons[button] && !buttonsLast[button] else false
    }

    fun updateMouse(camera: Camera, allowRotation: Boolean) {
        // If we just locked the cursor, don't rotate this frame (prevents snapping)
        if (firstMouse) {
            lastMouseX = mouseX
            lastMouseY = mouseY
            firstMouse = false // Normal rotation resumes next frame
            return
        }

        // Calculate offset
        val xOffset = mouseX - lastMouseX
        val yOffset = mouseY - lastMouseY

        lastMouseX = mouseX
        lastMouseY = mouseY

        // Send to com.kotlin.game.engine.graphics.Camera
        if (allowRotation) camera.rotate(xOffset.toFloat(), yOffset.toFloat())
    }

    fun setCursorMode(locked: Boolean) {
        isCursorLocked = locked
        if (locked) {
            glfwSetInputMode(windowHandle, GLFW_CURSOR, GLFW_CURSOR_DISABLED)
            // Reset flag so next frame ignores the jump
            firstMouse = true
        } else {
            glfwSetInputMode(windowHandle, GLFW_CURSOR, GLFW_CURSOR_NORMAL)
        }
    }

    fun cleanup() {
        glfwSetKeyCallback(windowHandle, prevKeyCallback)?.free()
        glfwSetMouseButtonCallback(windowHandle, prevMouseCallback)?.free()
        glfwSetScrollCallback(windowHandle, prevScrollCallback)?.free()
        glfwSetCursorPosCallback(windowHandle, prevCursorPosCallback)?.free()
    }
}
