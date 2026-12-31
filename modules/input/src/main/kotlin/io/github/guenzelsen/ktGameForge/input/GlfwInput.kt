package io.github.guenzelsen.ktGameForge.input

import imgui.ImGui
import io.github.guenzelsen.ktGameForge.input.api.GamepadButton
import io.github.guenzelsen.ktGameForge.input.api.GamepadSticks
import io.github.guenzelsen.ktGameForge.input.api.InputState
import io.github.guenzelsen.ktGameForge.math.Camera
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
import org.lwjgl.glfw.GLFWGamepadState
import org.lwjgl.glfw.GLFWKeyCallback
import org.lwjgl.glfw.GLFWMouseButtonCallback
import org.lwjgl.glfw.GLFWScrollCallback

/** Tracks GLFW input while forwarding callbacks to ImGui. */
class GlfwInput(
    private val windowHandle: Long,
) : InputState,
    AutoCloseable {
    private val keys = BooleanArray(GLFW.GLFW_KEY_LAST + 1)
    private val buttons = BooleanArray(GLFW.GLFW_MOUSE_BUTTON_LAST + 1)
    private val keysLast = BooleanArray(GLFW.GLFW_KEY_LAST + 1)
    private val buttonsLast = BooleanArray(GLFW.GLFW_MOUSE_BUTTON_LAST + 1)
    private var lastMouseX = 0.0
    private var lastMouseY = 0.0
    private var firstMouse = true
    private val pad = GamepadButtons()
    private val padState = GLFWGamepadState.calloc()

    override var gamepadEnabled = true
    override var gamepadSlot: Int? = null
        private set
    override var gamepadSticks = GamepadSticks()
        private set
    override val gamepadConnected: Boolean get() = gamepadSlot != null

    var mouseX = 0.0
    var mouseY = 0.0
    override var isCursorLocked = true
        private set

    // Keep ImGui's callbacks so both systems receive input.
    private var prevKeyCallback: GLFWKeyCallback? = null
    private var prevMouseCallback: GLFWMouseButtonCallback? = null
    private var prevScrollCallback: GLFWScrollCallback? = null
    private var prevCursorPosCallback: GLFWCursorPosCallback? = null

    private companion object {
        const val TRIGGER_THRESHOLD = 0f
    }

    init {
        setCursorMode(true)

        prevKeyCallback = glfwSetKeyCallback(windowHandle, null)
        glfwSetKeyCallback(windowHandle) { window, key, scancode, action, mods ->
            if (key == GLFW_KEY_TAB && action == GLFW_PRESS && !ImGui.getIO().wantCaptureKeyboard) {
                setCursorMode(!isCursorLocked)
            }

            if (key in keys.indices) {
                keys[key] = (action != GLFW_RELEASE)
            }
            prevKeyCallback?.invoke(window, key, scancode, action, mods)
        }

        prevMouseCallback = glfwSetMouseButtonCallback(windowHandle, null)
        glfwSetMouseButtonCallback(windowHandle) { window, button, action, mods ->
            if (button in buttons.indices) {
                buttons[button] = (action != GLFW_RELEASE)
            }
            prevMouseCallback?.invoke(window, button, action, mods)
        }

        prevScrollCallback = glfwSetScrollCallback(windowHandle, null)
        glfwSetScrollCallback(windowHandle) { window, xoffset, yoffset ->
            prevScrollCallback?.invoke(window, xoffset, yoffset)
        }

        prevCursorPosCallback = glfwSetCursorPosCallback(windowHandle, null)
        glfwSetCursorPosCallback(windowHandle) { window, x, y ->
            mouseX = x
            mouseY = y

            prevCursorPosCallback?.invoke(window, x, y)
        }
    }

    /**
     * Reads the first connected gamepad with a known button mapping, keeping the current one while it stays.
     * GLFW reports gamepads to background windows too, so sticks and buttons read as released without focus.
     */
    override fun poll() {
        val current = gamepadSlot?.takeIf { GLFW.glfwJoystickIsGamepad(it) }
        val slot = current ?: (GLFW.GLFW_JOYSTICK_1..GLFW.GLFW_JOYSTICK_LAST).firstOrNull { GLFW.glfwJoystickIsGamepad(it) }
        if (!gamepadEnabled || slot == null || !GLFW.glfwGetGamepadState(slot, padState)) {
            gamepadSlot = null
            gamepadSticks = GamepadSticks()
            pad.clear()
            return
        }
        gamepadSlot = slot
        if (GLFW.glfwGetWindowAttrib(windowHandle, GLFW.GLFW_FOCUSED) != GLFW.GLFW_TRUE) {
            gamepadSticks = GamepadSticks()
            pad.loseFocus()
            return
        }
        gamepadSticks =
            GamepadSticks(
                padState.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_X),
                padState.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_Y),
                padState.axes(GLFW.GLFW_GAMEPAD_AXIS_RIGHT_X),
                padState.axes(GLFW.GLFW_GAMEPAD_AXIS_RIGHT_Y),
            )
        pad.poll(::isDown)
    }

    private fun isDown(button: GamepadButton): Boolean {
        val code =
            when (button) {
                GamepadButton.A -> GLFW.GLFW_GAMEPAD_BUTTON_A
                GamepadButton.B -> GLFW.GLFW_GAMEPAD_BUTTON_B
                GamepadButton.X -> GLFW.GLFW_GAMEPAD_BUTTON_X
                GamepadButton.START -> GLFW.GLFW_GAMEPAD_BUTTON_START
                GamepadButton.RIGHT_BUMPER -> GLFW.GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER
                GamepadButton.DPAD_UP -> GLFW.GLFW_GAMEPAD_BUTTON_DPAD_UP
                GamepadButton.DPAD_DOWN -> GLFW.GLFW_GAMEPAD_BUTTON_DPAD_DOWN
                GamepadButton.DPAD_LEFT -> GLFW.GLFW_GAMEPAD_BUTTON_DPAD_LEFT
                GamepadButton.DPAD_RIGHT -> GLFW.GLFW_GAMEPAD_BUTTON_DPAD_RIGHT
                // The trigger is an axis resting at -1.
                GamepadButton.RIGHT_TRIGGER -> return padState.axes(GLFW.GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER) > TRIGGER_THRESHOLD
            }
        return padState.buttons(code).toInt() == GLFW_PRESS
    }

    override fun isGamepadPressed(button: GamepadButton): Boolean = pad.isPressed(button)

    override fun isGamepadJustPressed(button: GamepadButton): Boolean = pad.isJustPressed(button)

    override fun justPressedKey(): Int? = keys.indices.firstOrNull { keys[it] && !keysLast[it] }

    override fun justPressedMouseButton(): Int? = buttons.indices.firstOrNull { buttons[it] && !buttonsLast[it] }

    /** Saves current input as the previous frame state. */
    override fun update() {
        System.arraycopy(keys, 0, keysLast, 0, keysLast.size)
        System.arraycopy(buttons, 0, buttonsLast, 0, buttonsLast.size)
        pad.endFrame()
    }

    /** Returns whether a key is down while keyboard input is available. */
    override fun isKeyPressed(
        key: Int,
        guiCaptures: Boolean,
    ): Boolean {
        if (guiCaptures) return false
        return if (key in keys.indices) keys[key] else false
    }

    /** Returns whether a key went down this frame. */
    override fun isKeyJustPressed(
        key: Int,
        guiCaptures: Boolean,
    ): Boolean {
        if (guiCaptures) return false
        return if (key in keys.indices) keys[key] && !keysLast[key] else false
    }

    /** Reports a new Escape key press. */
    override fun isEscapeJustPressed(): Boolean = isKeyJustPressed(GLFW.GLFW_KEY_ESCAPE)

    /** Returns whether a mouse button is down. */
    override fun isMouseButtonPressed(
        button: Int,
        guiCaptures: Boolean,
    ): Boolean {
        if (guiCaptures) return false
        return if (button in buttons.indices) buttons[button] else false
    }

    /** Returns whether a mouse button went down this frame. */
    override fun isMouseButtonJustPressed(
        button: Int,
        guiCaptures: Boolean,
    ): Boolean {
        if (guiCaptures) return false
        return if (button in buttons.indices) buttons[button] && !buttonsLast[button] else false
    }

    /** Reports a new primary mouse button press. */
    override fun isPrimaryMouseButtonJustPressed(guiCaptures: Boolean): Boolean = isMouseButtonJustPressed(GLFW.GLFW_MOUSE_BUTTON_LEFT, guiCaptures)

    /** Applies mouse movement to the camera when rotation is allowed. */
    override fun updateMouse(
        camera: Camera,
        allowRotation: Boolean,
    ) {
        // Ignore the first cursor jump after locking.
        if (firstMouse) {
            lastMouseX = mouseX
            lastMouseY = mouseY
            firstMouse = false
            return
        }

        val xOffset = mouseX - lastMouseX
        val yOffset = mouseY - lastMouseY

        lastMouseX = mouseX
        lastMouseY = mouseY

        if (allowRotation) camera.rotate(xOffset.toFloat(), yOffset.toFloat())
    }

    /** Locks or releases the GLFW cursor. */
    override fun setCursorMode(locked: Boolean) {
        isCursorLocked = locked
        if (locked) {
            glfwSetInputMode(windowHandle, GLFW_CURSOR, GLFW_CURSOR_DISABLED)
            firstMouse = true
        } else {
            glfwSetInputMode(windowHandle, GLFW_CURSOR, GLFW_CURSOR_NORMAL)
        }
    }

    /** Releases resources owned by this instance. */
    override fun close() {
        glfwSetKeyCallback(windowHandle, prevKeyCallback)?.free()
        glfwSetMouseButtonCallback(windowHandle, prevMouseCallback)?.free()
        glfwSetScrollCallback(windowHandle, prevScrollCallback)?.free()
        glfwSetCursorPosCallback(windowHandle, prevCursorPosCallback)?.free()
        padState.free()
    }
}
