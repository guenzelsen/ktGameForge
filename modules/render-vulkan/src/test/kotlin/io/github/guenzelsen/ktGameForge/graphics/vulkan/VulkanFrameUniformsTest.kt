package io.github.guenzelsen.ktGameForge.graphics.vulkan

import io.github.guenzelsen.ktGameForge.graphics.SceneLighting
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.ComponentTypes
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.Light
import io.github.guenzelsen.ktGameForge.scene.LightKinds
import io.github.guenzelsen.ktGameForge.scene.Scene
import io.github.guenzelsen.ktGameForge.scene.SceneRenderView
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
        assertEquals(560, VulkanFrameUniforms.FOG_COLOR_OFFSET)
        assertEquals(576, VulkanFrameUniforms.FOG_RANGE_OFFSET)
        assertEquals(592, VulkanFrameUniforms.SIZE)
    }

    @Test
    fun packsFogColorAndRange() {
        val frame =
            VulkanSceneFrame(
                Matrix4f(),
                Matrix4f(),
                Vector3f(),
                null,
                0f,
                0,
                emptyList(),
                emptyList(),
                fog = VulkanSceneFrame.Fog(true, listOf(0.1f, 0.2f, 0.3f), 5f, 50f),
            )
        val buffer = ByteBuffer.allocateDirect(VulkanFrameUniforms.SIZE).order(ByteOrder.nativeOrder())

        VulkanFrameUniforms.pack(frame, buffer)

        assertEquals(0.2f, buffer.getFloat(VulkanFrameUniforms.FOG_COLOR_OFFSET + 4))
        assertEquals(1f, buffer.getFloat(VulkanFrameUniforms.FOG_COLOR_OFFSET + 12))
        assertEquals(5f, buffer.getFloat(VulkanFrameUniforms.FOG_RANGE_OFFSET))
        assertEquals(50f, buffer.getFloat(VulkanFrameUniforms.FOG_RANGE_OFFSET + 4))
    }

    @Test
    fun packsLightsShadowIndexAndParameters() {
        val scene = Scene()
        scene.add(
            GameObject(null).also {
                it.transform.position.set(1f, 2f, 3f)
                it.components.add(Light(ComponentFile(type = ComponentTypes.LIGHT, lightKind = LightKinds.POINT, range = 7f)))
            },
        )
        scene.add(
            GameObject(null).also {
                it.components.add(Light(ComponentFile(type = ComponentTypes.LIGHT, lightKind = LightKinds.DIRECTIONAL)))
            },
        )
        val frame =
            VulkanSceneFrame(
                Matrix4f().scale(2f),
                Matrix4f(),
                Vector3f(4f, 5f, 6f),
                SceneLighting.collect(SceneRenderView.of(scene), zZeroToOne = true),
                0.003f,
                1024,
                emptyList(),
                emptyList(),
            )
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
