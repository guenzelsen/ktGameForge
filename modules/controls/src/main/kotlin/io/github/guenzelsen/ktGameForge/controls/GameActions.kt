package io.github.guenzelsen.ktGameForge.controls

import io.github.guenzelsen.ktGameForge.input.api.ActionInput
import io.github.guenzelsen.ktGameForge.input.api.GamepadButton
import io.github.guenzelsen.ktGameForge.input.api.InputActionDeclaration
import io.github.guenzelsen.ktGameForge.input.api.InputDevice
import io.github.guenzelsen.ktGameForge.input.api.InputState

/**
 * Hands the game's own actions from frames to simulation steps, of which a frame can have none or several: a press waits
 * for the next step and is seen by that one only. Call [beginFrame] once per frame and [beginStep] before every step.
 */
class GameActions(
    private val declarations: Map<Enum<*>, InputActionDeclaration>,
    private val bindings: InputActions,
    private val input: InputState,
) : ActionInput {
    private class State {
        var down = false

        /** Held since before the game had the input, so it does not count until released. */
        var blocked = false

        /** Pressed, but no step has run since. */
        var pending = false
        var pressed = false
    }

    private val states = declarations.mapValues { State() }
    private var wasActive = false

    /**
     * Reads the devices. While [active] is false the game does not have the player's input, so nothing is down; what is
     * held when it returns, such as the click that closed a menu, is ignored until released.
     */
    fun beginFrame(active: Boolean) {
        val resumed = active && !wasActive
        wasActive = active
        states.forEach { (action, state) ->
            val declaration = declarations.getValue(action)
            val held = isHeld(declaration)
            if (!active || resumed) {
                state.blocked = held
                state.down = false
                state.pending = false
                state.pressed = false
                return@forEach
            }
            // At a low frame rate a tap can be over before the frame that reads it.
            val tapped = isJustPressed(declaration)
            state.blocked = state.blocked && held && !tapped
            val down = held && !state.blocked
            if (tapped || down && !state.down) state.pending = true
            state.down = down
        }
    }

    /** Gives the presses since the previous step to the next one. */
    fun beginStep() =
        states.values.forEach {
            it.pressed = it.pending
            it.pending = false
        }

    override fun isDown(action: Enum<*>): Boolean = state(action).let { it.down || it.pressed }

    override fun justPressed(action: Enum<*>): Boolean = state(action).pressed

    override fun label(action: Enum<*>): String {
        val declaration = declaration(action)
        val key = bindings.label(declaration.id)
        return if (input.gamepadConnected && declaration.gamepad != GamepadButton.NONE) "$key / ${declaration.gamepad.label}" else key
    }

    private fun isHeld(action: InputActionDeclaration): Boolean {
        val code = bindings.key(action.id)
        val bound =
            when (action.device) {
                InputDevice.KEYBOARD -> input.isKeyPressed(code)
                InputDevice.MOUSE -> input.isMouseButtonPressed(code)
            }
        return bound || input.isGamepadPressed(action.gamepad)
    }

    private fun isJustPressed(action: InputActionDeclaration): Boolean {
        val code = bindings.key(action.id)
        val bound =
            when (action.device) {
                InputDevice.KEYBOARD -> input.isKeyJustPressed(code)
                InputDevice.MOUSE -> input.isMouseButtonJustPressed(code)
            }
        return bound || input.isGamepadJustPressed(action.gamepad)
    }

    private fun declaration(action: Enum<*>) = requireNotNull(declarations[action]) { undeclared(action) }

    private fun state(action: Enum<*>) = requireNotNull(states[action]) { undeclared(action) }

    private fun undeclared(action: Enum<*>) = "'${action.javaClass.simpleName}.${action.name}' is not a declared input action"
}
