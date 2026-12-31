package io.github.guenzelsen.ktGameForge.kernel

import kotlin.test.Test
import kotlin.test.assertEquals

class SystemSchedulerTest {
    @Test
    fun `phases run in declaration order regardless of registration order`() {
        val calls = mutableListOf<Phase>()
        val scheduler = SystemScheduler()
        Phase.entries.reversed().forEach { phase -> scheduler.on(phase) { calls.add(phase) } }
        scheduler.step(0.1f)
        assertEquals(Phase.entries.toList(), calls)
    }

    @Test
    fun `steps in one phase run in registration order and receive the step length`() {
        val calls = mutableListOf<String>()
        val scheduler = SystemScheduler()
        scheduler.on(Phase.PHYSICS) { calls.add("first $it") }
        scheduler.on(Phase.PHYSICS) { calls.add("second $it") }
        scheduler.step(0.5f)
        assertEquals(listOf("first 0.5", "second 0.5"), calls)
    }

    @Test
    fun `a system installs its own steps`() {
        val calls = mutableListOf<Phase>()
        val system =
            object : EngineSystem {
                override fun install(scheduler: SystemScheduler) {
                    scheduler.on(Phase.POST) { calls.add(Phase.POST) }
                    scheduler.on(Phase.LIFECYCLE) { calls.add(Phase.LIFECYCLE) }
                }
            }
        SystemScheduler().also { it.install(system) }.step(0f)
        assertEquals(listOf(Phase.LIFECYCLE, Phase.POST), calls)
    }
}
