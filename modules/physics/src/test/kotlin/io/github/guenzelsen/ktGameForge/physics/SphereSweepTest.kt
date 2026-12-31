package io.github.guenzelsen.ktGameForge.physics

import io.github.guenzelsen.ktGameForge.math.AABB
import org.joml.Vector3f
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SphereSweepTest {
    private val radius = 0.25f
    private val wall = ConvexDistance.boxPlanes(AABB(Vector3f(0f, 0f, -5f), Vector3f(1f, 1f, 5f)))

    @Test fun `sphere moving into a face stops at the face with its normal`() {
        val hit = assertNotNull(SphereSweep.sweep(Vector3f(-2f, 0.5f, 0f), Vector3f(3f, 0f, 0f), radius, wall))
        assertEquals((-0.25f - -2f) / 3f, hit.time, 1e-4f)
        assertEquals(-1f, hit.normal.x, 1e-4f)
    }

    @Test fun `sphere sliding along a face is not blocked`() {
        assertNull(SphereSweep.sweep(Vector3f(-0.25f, 0.5f, 0f), Vector3f(0f, 0f, 2f), radius, wall))
    }

    @Test fun `sphere moving away from a face is not blocked`() {
        assertNull(SphereSweep.sweep(Vector3f(-0.25f, 0.5f, 0f), Vector3f(-2f, 0f, 0f), radius, wall))
    }

    @Test fun `sphere starting inside a solid is ignored so it can separate`() {
        assertNull(SphereSweep.sweep(Vector3f(0.5f, 0.5f, 0f), Vector3f(1f, 0f, 0f), radius, wall))
    }

    @Test fun `sphere passing a corner is rounded and hits with a diagonal normal`() {
        // Corner at the origin of a box occupying x,y >= 0. The path y = -0.2 grazes the corner at distance 0.25.
        val corner = ConvexDistance.boxPlanes(AABB(Vector3f(0f, 0f, -5f), Vector3f(5f, 5f, 5f)))
        val hit = assertNotNull(SphereSweep.sweep(Vector3f(-1f, -0.2f, 0f), Vector3f(3f, 0f, 0f), radius, corner))
        assertEquals(0.283f, hit.time, 2e-3f)
        assertEquals(-0.6f, hit.normal.x, 2e-3f)
        assertEquals(-0.8f, hit.normal.y, 2e-3f)
        assertEquals(1f, hit.normal.length(), 1e-4f)
    }
}
