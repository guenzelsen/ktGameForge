package io.github.guenzelsen.ktGameForge.math

import org.joml.Vector3f
import kotlin.test.Test
import kotlin.test.assertEquals

class TransformTest {
    @Test
    fun childPositionIncludesParentRotation() {
        val parent =
            Transform().apply {
                position.set(3f, 4f, 0f)
                rotation.z = 90f
            }
        val child =
            Transform().apply {
                this.parent = parent
                position.set(2f, 0f, 0f)
            }

        val world = child.getWorldMatrix().transformPosition(Vector3f())
        assertEquals(3f, world.x, 0.0001f)
        assertEquals(6f, world.y, 0.0001f)
        assertEquals(0f, world.z, 0.0001f)
    }
}
