package io.github.guenzelsen.ktGameForge.input

import io.github.guenzelsen.ktGameForge.input.api.GamepadButton
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GamepadButtonsTest {
    private val buttons = GamepadButtons()

    private fun poll(vararg down: GamepadButton) = buttons.poll { it in down }

    @Test
    fun `a press counts as new for one frame`() {
        poll(GamepadButton.A)
        assertTrue(buttons.isJustPressed(GamepadButton.A))
        buttons.endFrame()
        poll(GamepadButton.A)
        assertTrue(buttons.isPressed(GamepadButton.A))
        assertFalse(buttons.isJustPressed(GamepadButton.A))
    }

    @Test
    fun `losing focus releases held buttons`() {
        poll(GamepadButton.A)
        buttons.loseFocus()
        assertFalse(buttons.isPressed(GamepadButton.A))
    }

    @Test
    fun `a button held when focus returns waits for release`() {
        buttons.loseFocus()
        buttons.endFrame()
        poll(GamepadButton.A)
        assertFalse(buttons.isPressed(GamepadButton.A))
        assertFalse(buttons.isJustPressed(GamepadButton.A))

        poll(GamepadButton.A, GamepadButton.B)
        assertFalse(buttons.isPressed(GamepadButton.A))
        assertTrue(buttons.isJustPressed(GamepadButton.B))

        poll()
        poll(GamepadButton.A)
        assertTrue(buttons.isJustPressed(GamepadButton.A))
    }
}
