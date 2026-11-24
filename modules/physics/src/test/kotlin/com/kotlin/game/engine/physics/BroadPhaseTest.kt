package com.kotlin.game.engine.physics

import com.kotlin.game.engine.scene.Collider
import com.kotlin.game.engine.scene.GameObject
import org.junit.jupiter.api.Test
import kotlin.random.Random
import kotlin.test.*

class BroadPhaseTest {
    @Test fun `sweep matches brute force with rotated and negative scale bounds`() {
        val random = Random(42)
        val objects =
            (0..150).map {
                GameObject(null).also {
                    it.components.add(Collider())
                    it.transform.position.set(random.nextFloat() * 10, random.nextFloat() * 10, random.nextFloat() * 10)
                    it.transform.rotation.y = random.nextFloat() * 360
                    it.transform.scale.x = -2f
                }
            }
        val expected = mutableSetOf<Set<GameObject>>()
        for (i in objects.indices) {
            for (j in i + 1 until objects.size) {
                if (objects[i].colliderBounds()!!.intersects(objects[j].colliderBounds()!!)) expected.add(setOf(objects[i], objects[j]))
            }
        }
        assertEquals(expected, BroadPhase(objects).overlaps().map { setOf(it.first, it.second) }.toSet())
    }

    @Test fun `pair identity remains stable when sweep ordering changes`() {
        val a = GameObject(null).also { it.components.add(Collider()) }
        val b =
            GameObject(null).also {
                it.components.add(Collider())
                it.transform.position.x = 0.1f
            }
        val before = BroadPhase(listOf(a, b)).overlaps()
        b.transform.position.x = -0.1f
        assertEquals(before, BroadPhase(listOf(a, b)).overlaps())
    }
}
