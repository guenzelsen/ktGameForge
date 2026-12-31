package io.github.guenzelsen.ktGameForge.input.api

import io.github.guenzelsen.ktGameForge.math.Camera

/**
 * Keyboard, mouse, and cursor state as the engine sees it. Key and button codes are GLFW constants. Methods with a
 * `guiCaptures` flag report nothing while the editor UI owns the device.
 */
interface InputState {
    /** Whether the cursor is captured for mouse look. */
    val isCursorLocked: Boolean

    /** Reads devices that are polled instead of reporting events; call once per frame before reading input. */
    fun poll()

    /** False ignores gamepads, for games that do not support them; applies from the next [poll]. */
    var gamepadEnabled: Boolean

    /** Whether a gamepad is connected and enabled. */
    val gamepadConnected: Boolean

    /** The gamepad's slot, where 0 is the first; null without a gamepad. */
    val gamepadSlot: Int?

    /** Stick positions of the gamepad, centered without one. */
    val gamepadSticks: GamepadSticks

    /** Returns whether a gamepad [button] is down. */
    fun isGamepadPressed(button: GamepadButton): Boolean

    /** Returns whether a gamepad [button] went down this frame. */
    fun isGamepadJustPressed(button: GamepadButton): Boolean

    /** The code of a key that went down this frame, or null; used to capture key bindings. */
    fun justPressedKey(): Int?

    /** The code of a mouse button that went down this frame, or null. */
    fun justPressedMouseButton(): Int?

    /** Saves current input as the previous frame state; call once per frame after reading it. */
    fun update()

    /** Returns whether [key] is down. */
    fun isKeyPressed(
        key: Int,
        guiCaptures: Boolean = false,
    ): Boolean

    /** Returns whether [key] went down this frame. */
    fun isKeyJustPressed(
        key: Int,
        guiCaptures: Boolean = false,
    ): Boolean

    /** Reports a new Escape key press. */
    fun isEscapeJustPressed(): Boolean

    /** Returns whether a mouse [button] is down. */
    fun isMouseButtonPressed(
        button: Int,
        guiCaptures: Boolean = false,
    ): Boolean

    /** Returns whether a mouse [button] went down this frame. */
    fun isMouseButtonJustPressed(
        button: Int,
        guiCaptures: Boolean = false,
    ): Boolean

    /** Reports a new primary mouse button press. */
    fun isPrimaryMouseButtonJustPressed(guiCaptures: Boolean = false): Boolean

    /** Applies mouse movement to [camera] when [allowRotation] is true. */
    fun updateMouse(
        camera: Camera,
        allowRotation: Boolean,
    )

    /** Captures or releases the cursor. */
    fun setCursorMode(locked: Boolean)
}
