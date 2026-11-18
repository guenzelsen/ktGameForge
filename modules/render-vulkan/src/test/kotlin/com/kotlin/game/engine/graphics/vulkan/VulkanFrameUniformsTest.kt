package com.kotlin.game.engine.graphics.vulkan

import com.kotlin.game.engine.graphics.SceneLighting
import com.kotlin.game.engine.scene.ComponentFile
import com.kotlin.game.engine.scene.ComponentTypes
import com.kotlin.game.engine.scene.GameObject
import com.kotlin.game.engine.scene.Light
import com.kotlin.game.engine.scene.LightKinds
import com.kotlin.game.engine.scene.Scene
import com.kotlin.game.engine.scene.SceneRenderView
import org.joml.Matrix4f
import org.joml.Vector3f
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertEquals

class VulkanFrameUniformsTest {
    @Test
    fun layoutMatchesStd140FrameBlock() {
        // mat4, mat4, vec4, ivec4, vec4, then three vec4[8] arrays.
        assertEquals(64, VulkanFrameUniforms.LIGHT_MATRIX_OFFSET)
        assertEquals(128, VulkanFrameUniforms.VIEW_POSITION_OFFSET)
        assertEquals(144, VulkanFrameUniforms.COUNTS_OFFSET)
        assertEquals(160, VulkanFrameUniforms.PARAMETERS_OFFSET)
        assertEquals(176, VulkanFrameUniforms.LIGHT_POSITION_OFFSET)
        assertEquals(304, VulkanFrameUniforms.LIGHT_DIRECTION_OFFSET)
        assertEquals(432, VulkanFrameUniforms.LIGHT_COLOR_OFFSET)
        assertEquals(560, VulkanFrameUniforms.SIZE)
    }

    @Test
    fun packsLightsShadowIndexAndParameters() {
        val scene = Scene()
        scene.add(GameObject(null).also {
            it.transform.position.set(1f, 2f, 3f)
            it.components.add(Light(ComponentFile(type = ComponentTypes.LIGHT, lightKind = LightKinds.POINT, range = 7f)))
        })
        scene.add(GameObject(null).also {
            it.components.add(Light(ComponentFile(type = ComponentTypes.LIGHT, lightKind = LightKinds.DIRECTIONAL)))
        })
        val frame = VulkanSceneFrame(Matrix4f().scale(2f), Matrix4f(), Vector3f(4f, 5f, 6f),
            SceneLighting.collect(SceneRenderView.of(scene), zZeroToOne = true), 0.003f, 1024, emptyList(), emptyList())
        val buffer = ByteBuffer.allocateDirect(VulkanFrameUniforms.SIZE).order(ByteOrder.nativeOrder())

        VulkanFrameUniforms.pack(frame, buffer)

        assertEquals(2f, buffer.getFloat(0))
        assertEquals(6f, buffer.getFloat(VulkanFrameUniforms.VIEW_POSITION_OFFSET + 8))
        assertEquals(2, buffer.getInt(VulkanFrameUniforms.COUNTS_OFFSET))
        assertEquals(1, buffer.getInt(VulkanFrameUniforms.COUNTS_OFFSET + 4))
        assertEquals(0.003f, buffer.getFloat(VulkanFrameUniforms.PARAMETERS_OFFSET))
        assertEquals(SceneLighting.AMBIENT, buffer.getFloat(VulkanFrameUniforms.PARAMETERS_OFFSET + 4))
        assertEquals(3f, buffer.getFloat(VulkanFrameUniforms.LIGHT_POSITION_OFFSET + 8))
        assertEquals(VulkanFrameUniforms.POINT_KIND, buffer.getFloat(VulkanFrameUniforms.LIGHT_POSITION_OFFSET + 12))
        assertEquals(7f, buffer.getFloat(VulkanFrameUniforms.LIGHT_DIRECTION_OFFSET + 12))
        assertEquals(VulkanFrameUniforms.DIRECTIONAL_KIND, buffer.getFloat(VulkanFrameUniforms.LIGHT_POSITION_OFFSET + 16 + 12))
    }
}
