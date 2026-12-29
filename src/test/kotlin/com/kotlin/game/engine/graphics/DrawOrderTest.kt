package com.kotlin.game.engine.graphics

import com.kotlin.game.engine.graphics.port.RenderMaterial
import com.kotlin.game.engine.graphics.port.Renderable
import com.kotlin.game.engine.graphics.resource.AlphaMode
import com.kotlin.game.engine.graphics.resource.MaterialAlpha
import com.kotlin.game.engine.graphics.resource.MeshResource
import com.kotlin.game.engine.math.AABB
import org.joml.Matrix4f
import org.joml.Vector3f
import kotlin.test.Test
import kotlin.test.assertEquals

class DrawOrderTest {
    private val mesh =
        object : MeshResource {
            override val min = Vector3f(-1f)
            override val max = Vector3f(1f)
            override val color = Vector3f(1f)
            override val importedTexture: String? = null

            override fun close() {}
        }

    private fun at(
        z: Float,
        mode: AlphaMode,
    ) = Renderable(
        mesh,
        null,
        Matrix4f().translation(0f, 0f, z),
        AABB(Vector3f(-1f, -1f, z - 1f), Vector3f(1f, 1f, z + 1f)),
        RenderMaterial(null, 0f, 1f, MaterialAlpha(mode)),
    )

    @Test
    fun `blended surfaces follow solid ones from far to near`() {
        val near = at(-2f, AlphaMode.BLEND)
        val solid = at(-9f, AlphaMode.OPAQUE)
        val far = at(-8f, AlphaMode.BLEND)
        val masked = at(-1f, AlphaMode.MASK)

        assertEquals(listOf(solid, masked, far, near), DrawOrder.sort(listOf(near, solid, far, masked), Vector3f()))
        // Seen from behind, the order of the blended surfaces turns around.
        assertEquals(listOf(solid, masked, near, far), DrawOrder.sort(listOf(near, solid, far, masked), Vector3f(0f, 0f, -20f)))
    }
}
