package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.audio.api.SoundRequested
import io.github.guenzelsen.ktGameForge.scene.BehaviorTypes
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.ComponentTypes
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.OverlapEvent
import io.github.guenzelsen.ktGameForge.scene.Scene
import io.github.guenzelsen.ktGameForge.testing.FakeAudioOutput
import io.github.guenzelsen.ktGameForge.testing.simulation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SimulationEventsTest {
    private fun body(kind: String) =
        GameObject(null).also {
            it.setComponents(listOf(ComponentFile(), ComponentFile(type = ComponentTypes.RIGID_BODY, body = kind, gravity = false)))
        }

    @Test
    fun `overlap changes are published as events`() {
        val scene = Scene()
        val a = body("trigger")
        val b = body("dynamic")
        scene.add(a)
        scene.add(b)
        val events = mutableListOf<OverlapEvent>()
        scene.events.subscribe<OverlapEvent.Began> { events.add(it) }
        scene.events.subscribe<OverlapEvent.Ended> { events.add(it) }
        scene.simulation.step(0f)
        assertEquals(1, events.count { it is OverlapEvent.Began })
        b.transform.position.x = 10f
        scene.simulation.step(0f)
        assertEquals(1, events.count { it is OverlapEvent.Ended })
    }

    @Test
    fun `an opening door asks for a sound that an audio adapter can play`() {
        val scene = Scene()
        val audio = FakeAudioOutput()
        scene.events.subscribe<SoundRequested> { audio.play(it.sound) }
        val plate =
            body("trigger").also {
                it.setComponents(
                    it.components.map { c -> c.config } +
                        ComponentFile(type = ComponentTypes.BEHAVIOR, behavior = BehaviorTypes.PRESSURE_PLATE),
                )
            }
        val door =
            GameObject(null).also {
                it.setComponents(listOf(ComponentFile(type = ComponentTypes.BEHAVIOR, behavior = BehaviorTypes.DOOR)))
            }
        scene.add(plate)
        scene.add(door)
        plate.components.last().config =
            plate.components
                .last()
                .config
                .copy(target = door.id.toString())
        scene.add(body("dynamic"))
        repeat(3) { scene.simulation.step(1f / 60f) }
        assertTrue(audio.played.isNotEmpty(), "door sound was not requested")
    }
}
