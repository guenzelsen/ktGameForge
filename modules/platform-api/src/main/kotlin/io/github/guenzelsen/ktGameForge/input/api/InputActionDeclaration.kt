package io.github.guenzelsen.ktGameForge.input.api

/**
 * An action the player triggers with a key or mouse button, which the settings menu can rebind, or with a fixed
 * gamepad button. [id] names it in saved settings, which all games of a player share, so it should name the game too.
 * [code] is the default GLFW key or button code on [device].
 */
data class InputActionDeclaration(
    val id: String,
    val label: String,
    val device: InputDevice,
    val code: Int,
    val gamepad: GamepadButton = GamepadButton.NONE,
) {
    init {
        require(id.isNotBlank()) { "An input action needs an ID" }
        require(label.isNotBlank()) { "Input action '$id' needs a label" }
        require(code >= 0) { "Input action '$id' needs a key or mouse button" }
        require(device != InputDevice.KEYBOARD || Key.RESERVED.none { it.code == code }) { "Input action '$id' uses a reserved key" }
        require(gamepad != GamepadButton.START) { "Input action '$id' uses the gamepad's Start button, which pauses the game" }
    }

    companion object {
        /** An action on the keyboard. */
        fun key(
            id: String,
            label: String,
            key: Key,
            gamepad: GamepadButton = GamepadButton.NONE,
        ) = InputActionDeclaration(id, label, InputDevice.KEYBOARD, key.code, gamepad)

        /** An action on the mouse. */
        fun mouse(
            id: String,
            label: String,
            button: MouseButton,
            gamepad: GamepadButton = GamepadButton.NONE,
        ) = InputActionDeclaration(id, label, InputDevice.MOUSE, button.code, gamepad)
    }
}
