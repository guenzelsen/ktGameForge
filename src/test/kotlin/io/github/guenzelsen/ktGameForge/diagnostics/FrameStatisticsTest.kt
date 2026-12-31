package io.github.guenzelsen.ktGameForge.diagnostics

import kotlin.test.Test
import kotlin.test.assertEquals

class FrameStatisticsTest {
    @Test
    fun nearestRankPercentilesOfOneHundredSamples() {
        val stats = FrameStatistics.of((1..100).map(Int::toDouble).shuffled())
        assertEquals(50.5, stats.mean, 1e-9)
        assertEquals(50.0, stats.p50)
        assertEquals(95.0, stats.p95)
        assertEquals(99.0, stats.p99)
        assertEquals(100.0, stats.max)
    }

    @Test
    fun singleAndEmptySamples() {
        assertEquals(FrameStatistics(4.0, 4.0, 4.0, 4.0, 4.0), FrameStatistics.of(listOf(4.0)))
        assertEquals(0.0, FrameStatistics.of(emptyList()).max)
    }
}
