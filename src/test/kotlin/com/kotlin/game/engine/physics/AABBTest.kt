package com.kotlin.game.engine.physics

import org.joml.Vector3f
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AABBTest {
    private val box = AABB(Vector3f(-1f, -1f, -1f), Vector3f(1f, 1f, 1f))

    @Test
    fun parallelRayOnFaceHits() {
        assertEquals(1f, box.intersectRay(Ray(Vector3f(-2f, 1f, 0f), Vector3f(1f, 0f, 0f))))
    }

    @Test
    fun parallelRayOutsideMisses() {
        assertNull(box.intersectRay(Ray(Vector3f(-2f, 2f, 0f), Vector3f(1f, 0f, 0f))))
    }

    @Test
    fun rayStartingInsideHitsAtOrigin() {
        assertEquals(0f, box.intersectRay(Ray(Vector3f(0f, 0f, 0f), Vector3f(1f, 0f, 0f))))
    }
}
