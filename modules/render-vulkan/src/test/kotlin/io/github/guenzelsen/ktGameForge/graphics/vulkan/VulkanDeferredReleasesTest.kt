package io.github.guenzelsen.ktGameForge.graphics.vulkan

import kotlin.test.Test
import kotlin.test.assertEquals

class VulkanDeferredReleasesTest {
    @Test
    fun releasesRunOnlyAfterTheirFrameCompletes() {
        val released = mutableListOf<String>()
        val releases = VulkanDeferredReleases()
        releases.retire(3) { released += "third" }
        releases.retire(1) { released += "first" }
        releases.collect(0)
        assertEquals(emptyList(), released)
        releases.collect(2)
        assertEquals(listOf("first"), released)
        releases.collect(3)
        assertEquals(listOf("first", "third"), released)
        assertEquals(0, releases.size)
    }

    @Test
    fun releasesForTheSameFrameKeepQueueOrder() {
        val released = mutableListOf<Int>()
        val releases = VulkanDeferredReleases()
        releases.retire(5) { released += 1 }
        releases.retire(5) { released += 2 }
        releases.collect(5)
        assertEquals(listOf(1, 2), released)
    }

    @Test
    fun closeRunsEveryPendingRelease() {
        var count = 0
        val releases = VulkanDeferredReleases()
        releases.retire(Long.MAX_VALUE - 1) { count++ }
        releases.retire(10) { count++ }
        releases.close()
        assertEquals(2, count)
    }
}
