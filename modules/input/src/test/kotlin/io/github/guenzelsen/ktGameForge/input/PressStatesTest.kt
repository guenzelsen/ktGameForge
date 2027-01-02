package io.github.guenzelsen.ktGameForge.input

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PressStatesTest {
    private val states = PressStates(LAST)

    @Test
    fun `a press counts as new for one frame, also while the key repeats`() {
        states.set(KEY, true)
        assertTrue(states.isJustPressed(KEY))
        assertEquals(KEY, states.firstJustPressed())

        states.endFrame()
        states.set(KEY, true)
        assertTrue(states.isDown(KEY))
        assertFalse(states.isJustPressed(KEY))
        assertNull(states.firstJustPressed())
    }

    @Test
    fun `a press released within the same frame still counts`() {
        states.set(KEY, true)
        states.set(KEY, false)

        assertFalse(states.isDown(KEY))
        assertTrue(states.isJustPressed(KEY))
        states.endFrame()
        assertFalse(states.isJustPressed(KEY))
    }

    @Test
    fun `a held key that is released and pressed within a frame is a new press`() {
        states.set(KEY, true)
        states.endFrame()
        states.set(KEY, false)
        states.set(KEY, true)

        assertTrue(states.isJustPressed(KEY))
    }

    @Test
    fun `unknown codes are ignored`() {
        listOf(-1, LAST + 1).forEach { code ->
            states.set(code, true)
            assertFalse(states.isDown(code))
            assertFalse(states.isJustPressed(code))
        }
    }

    private companion object {
        const val LAST = 7
        const val KEY = 3
    }
}
