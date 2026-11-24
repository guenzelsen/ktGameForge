package com.kotlin.game.engine.input.api

import com.kotlin.game.engine.math.Camera

/**
 * Keyboard, mouse, and cursor state as the engine sees it. Key and button codes are GLFW constants. Methods with a
 * `guiCaptures` flag report nothing while the editor UI owns the device.
 */
interface InputState {
    /** Whether the cursor is captured for mouse look. */
    val isCursorLocked: Boolean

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
