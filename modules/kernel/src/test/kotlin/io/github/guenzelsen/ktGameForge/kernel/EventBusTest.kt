package io.github.guenzelsen.ktGameForge.kernel

import kotlin.test.Test
import kotlin.test.assertEquals

class EventBusTest {
    private data class Ping(
        val value: Int,
    )

    private data class Pong(
        val value: Int,
    )

    @Test
    fun `handlers receive only events of their type in subscription order`() {
        val bus = EventBus()
        val seen = mutableListOf<String>()
        bus.subscribe<Ping> { seen.add("a${it.value}") }
        bus.subscribe<Ping> { seen.add("b${it.value}") }
        bus.subscribe<Pong> { seen.add("pong${it.value}") }
        bus.publish(Ping(1))
        bus.publish(Pong(2))
        assertEquals(listOf("a1", "b1", "pong2"), seen)
    }

    @Test
    fun `publishing without subscribers is harmless and handlers may subscribe while handling`() {
        val bus = EventBus()
        bus.publish(Ping(0))
        var late = 0
        bus.subscribe<Ping> { bus.subscribe<Pong> { late++ } }
        bus.publish(Ping(1))
        bus.publish(Pong(1))
        assertEquals(1, late)
    }
}
