package io.github.guenzelsen.ktGameForge.kernel

import kotlin.test.Test
import kotlin.test.assertEquals

class FixedStepClockTest {
    @Test
    fun simulationTimeMatchesAtDifferentRenderRates() {
        fun simulate(
            frames: Int,
            frameSeconds: Double,
        ): Float {
            val clock = FixedStepClock()
            var simulated = 0f
            repeat(frames) { clock.advance(frameSeconds) { simulated += it } }
            return simulated
        }

        assertEquals(simulate(60, 1.0 / 60.0), simulate(30, 1.0 / 30.0))
    }

    @Test
    fun longFrameHasBoundedCatchUp() {
        val clock = FixedStepClock()
        var steps = 0
        clock.advance(1.0) { steps++ }
        assertEquals(5, steps)
    }
}
