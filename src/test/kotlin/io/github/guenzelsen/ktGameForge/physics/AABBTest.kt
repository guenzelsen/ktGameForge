package io.github.guenzelsen.ktGameForge.physics

import io.github.guenzelsen.ktGameForge.math.AABB
import io.github.guenzelsen.ktGameForge.math.Ray
import org.joml.Vector3f
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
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

    private fun unit(
        x: Float,
        y: Float = 0f,
    ) = AABB(Vector3f(x - 0.5f, y - 0.5f, -0.5f), Vector3f(x + 0.5f, y + 0.5f, 0.5f))

    @Test
    fun sweepStopsAtTimeOfImpactWithNormal() {
        val hit = assertNotNull(unit(0f).sweep(Vector3f(10f, 0f, 0f), unit(5f)))
        assertEquals(0.4f, hit.time, 1e-5f)
        assertEquals(-1f, hit.normal.x)
    }

    @Test
    fun sweepCannotTunnelThroughThinBox() {
        val wall = AABB(Vector3f(4.95f, -2f, -2f), Vector3f(5.05f, 2f, 2f))
        assertNotNull(unit(0f).sweep(Vector3f(100f, 0f, 0f), wall))
    }

    @Test
    fun sweepSlidesAlongTouchingFaceAndIgnoresMisses() {
        assertNull(unit(0f).sweep(Vector3f(0f, 0f, 3f), unit(1f)))
        assertNull(unit(0f).sweep(Vector3f(0f, 5f, 0f), unit(1f)))
        assertNull(unit(0f).sweep(Vector3f(-3f, 0f, 0f), unit(2f)))
    }

    @Test
    fun sweepRestingOnSurfaceHitsAtTimeZero() {
        val floor = AABB(Vector3f(-5f, -1f, -5f), Vector3f(5f, 0f, 5f))
        val hit = assertNotNull(unit(0f, 0.5f).sweep(Vector3f(0f, -0.1f, 0f), floor))
        assertEquals(0f, hit.time)
        assertEquals(1f, hit.normal.y)
    }

    @Test
    fun sweepIgnoresDeepPenetration() {
        assertNull(unit(0f).sweep(Vector3f(1f, 0f, 0f), unit(0.2f)))
    }
}
