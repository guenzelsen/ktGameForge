package io.github.guenzelsen.ktGameForge.physics

import io.github.guenzelsen.ktGameForge.math.AABB
import org.joml.Vector3f
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class ConvexDistanceTest {
    private val unitBox = ConvexDistance.boxPlanes(AABB(Vector3f(-0.5f), Vector3f(0.5f)))

    @Test fun `distance to a face is the perpendicular gap`() {
        val closest = ConvexDistance.closest(Vector3f(2f, 0f, 0f), unitBox)
        assertEquals(1.5f, closest.distance, 1e-5f)
        assertEquals(0.5f, closest.point.x, 1e-5f)
    }

    @Test fun `distance to a corner is measured to the vertex`() {
        val closest = ConvexDistance.closest(Vector3f(1f, 1f, 1f), unitBox)
        assertEquals(Math.sqrt(0.75).toFloat(), closest.distance, 1e-5f)
        assertEquals(0.5f, closest.point.y, 1e-5f)
        assertEquals(0.5f, closest.point.z, 1e-5f)
    }

    @Test fun `distance to an edge is measured to the nearest point of the edge`() {
        val closest = ConvexDistance.closest(Vector3f(1f, 1f, 0f), unitBox)
        assertEquals(Math.sqrt(0.5).toFloat(), closest.distance, 1e-5f)
        assertEquals(0f, closest.point.z, 1e-5f)
    }

    @Test fun `points inside have a negative distance to the nearest face`() {
        assertEquals(-0.5f, ConvexDistance.closest(Vector3f(0f), unitBox).distance, 1e-5f)
    }
}
