package io.github.guenzelsen.ktGameForge.input

import io.github.guenzelsen.ktGameForge.input.api.GamepadButton

/** Button state of the gamepad, which only counts while the window has focus. */
internal class GamepadButtons {
    private val pressed = BooleanArray(GamepadButton.entries.size)
    private val pressedLast = BooleanArray(GamepadButton.entries.size)
    private val blocked = BooleanArray(GamepadButton.entries.size)

    /** Takes over the buttons that [isDown] reports. Those held when focus returns stay ignored until released. */
    fun poll(isDown: (GamepadButton) -> Boolean) =
        GamepadButton.entries.forEach {
            val down = isDown(it)
            blocked[it.ordinal] = blocked[it.ordinal] && down
            pressed[it.ordinal] = down && !blocked[it.ordinal]
        }

    /** Releases every button, for a gamepad that is gone. */
    fun clear() {
        pressed.fill(false)
        blocked.fill(false)
    }

    /** Releases every button while the window is in the background. */
    fun loseFocus() {
        pressed.fill(false)
        blocked.fill(true)
    }

    /** Saves the current state as the previous frame's. */
    fun endFrame() {
        pressed.copyInto(pressedLast)
    }

    /** Whether [button] is down. */
    fun isPressed(button: GamepadButton): Boolean = pressed[button.ordinal]

    /** Whether [button] went down this frame. */
    fun isJustPressed(button: GamepadButton): Boolean = pressed[button.ordinal] && !pressedLast[button.ordinal]
}
