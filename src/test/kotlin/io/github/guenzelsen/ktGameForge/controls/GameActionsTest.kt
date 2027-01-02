package io.github.guenzelsen.ktGameForge.controls

import io.github.guenzelsen.ktGameForge.input.api.GamepadButton
import io.github.guenzelsen.ktGameForge.input.api.InputActionDeclaration
import io.github.guenzelsen.ktGameForge.input.api.Key
import io.github.guenzelsen.ktGameForge.input.api.MouseButton
import io.github.guenzelsen.ktGameForge.testing.FakeInputState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GameActionsTest {
    private enum class Controls { BOOST, FIRE, UNDECLARED }

    private val declarations =
        mapOf<Enum<*>, InputActionDeclaration>(
            Controls.BOOST to InputActionDeclaration.key("test/BOOST", "Boost", Key.F, GamepadButton.Y),
            Controls.FIRE to InputActionDeclaration.mouse("test/FIRE", "Fire", MouseButton.RIGHT),
        )
    private val input = FakeInputState()
    private val bindings = InputActions(gameActions = declarations.values)
    private val actions = GameActions(declarations, bindings, input)

    /** One frame with [steps] simulation steps; returns what each saw of Boost as held and just pressed. */
    private fun frame(
        steps: Int = 1,
        active: Boolean = true,
    ): List<Pair<Boolean, Boolean>> {
        actions.beginFrame(active)
        val seen =
            List(steps) {
                actions.beginStep()
                actions.isDown(Controls.BOOST) to actions.justPressed(Controls.BOOST)
            }
        input.update()
        return seen
    }

    @Test
    fun `a press is seen by one step, also when a frame has several`() {
        frame()
        input.press(Key.F.code)

        assertEquals(listOf(true to true, true to false), frame(steps = 2))
        assertEquals(listOf(true to false), frame())
        input.release(Key.F.code)
        assertEquals(listOf(false to false), frame())
    }

    @Test
    fun `a press in a frame without a step waits for the next step`() {
        frame()
        input.press(Key.F.code)
        frame(steps = 0)
        input.release(Key.F.code)

        assertEquals(listOf(true to true, false to false), frame(steps = 2))
    }

    @Test
    fun `a tap that is over before the frame reads it still counts once`() {
        frame()
        input.press(Key.F.code)
        input.release(Key.F.code)

        assertEquals(listOf(true to true, false to false), frame(steps = 2))
        assertEquals(listOf(false to false), frame())
    }

    @Test
    fun `nothing is down while inactive, and what was held counts only after its release`() {
        frame()
        input.press(Key.F.code)
        frame(steps = 0)

        assertEquals(listOf(false to false), frame(active = false))
        assertEquals(listOf(false to false), frame())
        assertEquals(listOf(false to false), frame())
        input.release(Key.F.code)
        frame()
        input.press(Key.F.code)
        assertEquals(listOf(true to true), frame())
    }

    @Test
    fun `a gamepad button and a rebound mouse button trigger actions too`() {
        frame()
        input.press(GamepadButton.Y)
        assertEquals(listOf(true to true), frame())

        bindings.apply(mapOf("test/FIRE" to MouseButton.MIDDLE.code))
        input.pressButton(MouseButton.RIGHT.code)
        frame()
        assertFalse(actions.isDown(Controls.FIRE))
        input.pressButton(MouseButton.MIDDLE.code)
        frame()
        assertTrue(actions.isDown(Controls.FIRE))
    }

    @Test
    fun `labels name the binding, and the gamepad button when one is connected`() {
        assertEquals("Mouse 2", actions.label(Controls.FIRE))
        input.gamepadSlot = 0
        bindings.apply(mapOf("test/BOOST" to Key.SPACE.code))

        assertEquals("Space / Y", actions.label(Controls.BOOST))
        assertEquals("Mouse 2", actions.label(Controls.FIRE))
        assertEquals("Y Boost", bindings.gamepadControls())
    }

    @Test
    fun `a saved binding is dropped when its action changed the device`() {
        bindings.apply(mapOf("test/BOOST" to MouseButton.RIGHT.code, "test/FIRE" to Key.F.code))

        assertEquals(Key.F.code, bindings.key("test/BOOST"))
        assertEquals(MouseButton.RIGHT.code, bindings.key("test/FIRE"))
    }

    @Test
    fun `an undeclared action is an error`() {
        assertFailsWith<IllegalArgumentException> { actions.isDown(Controls.UNDECLARED) }
    }
}
