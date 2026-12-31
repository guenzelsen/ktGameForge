package io.github.guenzelsen.ktGameForge.physics

import io.github.guenzelsen.ktGameForge.math.AABB
import io.github.guenzelsen.ktGameForge.math.Bounds
import io.github.guenzelsen.ktGameForge.math.Transform
import org.joml.Vector3f
import kotlin.test.Test
import kotlin.test.assertEquals

class BoundsTest {
    @Test
    fun rotationAndParentTransformAreIncluded() {
        val parent =
            Transform().apply {
                position.set(5f, 0f, 0f)
                rotation.z = 90f
            }
        val child =
            Transform().apply {
                this.parent = parent
                position.set(2f, 0f, 0f)
                scale.set(-2f, 1f, 1f)
            }
        val bounds =
            Bounds.transform(
                AABB(Vector3f(0f, 0f, 0f), Vector3f(1f, 1f, 1f)),
                child.getWorldMatrix(),
            )
        assertEquals(4f, bounds.min.x, 0.0001f)
        assertEquals(5f, bounds.max.x, 0.0001f)
        assertEquals(0f, bounds.min.y, 0.0001f)
        assertEquals(2f, bounds.max.y, 0.0001f)
    }
}
