package io.github.guenzelsen.ktGameForge.kernel

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RunStateTest {
    @Test
    fun `a step is only requested while paused and is consumed once`() {
        val state = RunState()
        state.requestStep()
        assertFalse(state.consumeStep())
        state.mode = RunMode.PAUSED
        state.requestStep()
        assertTrue(state.stepRequested)
        assertTrue(state.consumeStep())
        assertFalse(state.consumeStep())
    }
}
