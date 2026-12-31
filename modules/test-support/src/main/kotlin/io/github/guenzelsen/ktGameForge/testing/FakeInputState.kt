package io.github.guenzelsen.ktGameForge.testing

import io.github.guenzelsen.ktGameForge.input.api.GamepadButton
import io.github.guenzelsen.ktGameForge.input.api.GamepadSticks
import io.github.guenzelsen.ktGameForge.input.api.InputState
import io.github.guenzelsen.ktGameForge.math.Camera

/** An [InputState] driven by tests: set which keys and buttons are down, then call [update] to end the frame. */
class FakeInputState : InputState {
    private val keys = mutableSetOf<Int>()
    private val buttons = mutableSetOf<Int>()
    private var keysLast = setOf<Int>()
    private var buttonsLast = setOf<Int>()
    override var isCursorLocked = true
        private set

    private val pad = mutableSetOf<GamepadButton>()
    private var padLast = setOf<GamepadButton>()

    override var gamepadEnabled = true
    override var gamepadSticks = GamepadSticks()
        get() = if (gamepadEnabled) field else GamepadSticks()
    override var gamepadSlot: Int? = null
        get() = field.takeIf { gamepadEnabled }
    override val gamepadConnected: Boolean get() = gamepadSlot != null

    fun press(button: GamepadButton) {
        pad.add(button)
    }

    fun release(button: GamepadButton) {
        pad.remove(button)
    }

    override fun poll() = Unit

    override fun isGamepadPressed(button: GamepadButton) = gamepadEnabled && button in pad

    override fun isGamepadJustPressed(button: GamepadButton) = gamepadEnabled && button in pad && button !in padLast

    override fun justPressedKey() = keys.firstOrNull { it !in keysLast }

    override fun justPressedMouseButton() = buttons.firstOrNull { it !in buttonsLast }

    fun press(key: Int) {
        keys.add(key)
    }

    fun release(key: Int) {
        keys.remove(key)
    }

    fun pressButton(button: Int) {
        buttons.add(button)
    }

    override fun update() {
        keysLast = keys.toSet()
        buttonsLast = buttons.toSet()
        padLast = pad.toSet()
    }

    override fun isKeyPressed(
        key: Int,
        guiCaptures: Boolean,
    ) = !guiCaptures && key in keys

    override fun isKeyJustPressed(
        key: Int,
        guiCaptures: Boolean,
    ) = !guiCaptures && key in keys && key !in keysLast

    override fun isEscapeJustPressed() = isKeyJustPressed(ESCAPE_KEY, false)

    override fun isMouseButtonPressed(
        button: Int,
        guiCaptures: Boolean,
    ) = !guiCaptures && button in buttons

    override fun isMouseButtonJustPressed(
        button: Int,
        guiCaptures: Boolean,
    ) = !guiCaptures && button in buttons && button !in buttonsLast

    override fun isPrimaryMouseButtonJustPressed(guiCaptures: Boolean) = isMouseButtonJustPressed(PRIMARY_BUTTON, guiCaptures)

    override fun updateMouse(
        camera: Camera,
        allowRotation: Boolean,
    ) = Unit

    override fun setCursorMode(locked: Boolean) {
        isCursorLocked = locked
    }

    private companion object {
        const val ESCAPE_KEY = 256
        const val PRIMARY_BUTTON = 0
    }
}
