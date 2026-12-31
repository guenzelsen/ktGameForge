package io.github.guenzelsen.ktGameForge.graphics

import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.ComponentTypes
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.Light
import io.github.guenzelsen.ktGameForge.scene.LightKinds
import io.github.guenzelsen.ktGameForge.scene.Scene
import io.github.guenzelsen.ktGameForge.scene.SceneRenderView
import org.joml.Vector3f
import org.joml.Vector4f
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SceneLightingTest {
    private fun light(
        kind: String,
        configure: GameObject.() -> Unit = {},
    ) = GameObject(null).also {
        it.components.add(Light(ComponentFile(type = ComponentTypes.LIGHT, lightKind = kind)))
        it.configure()
    }

    @Test
    fun capsLightsAndSkipsSingularTransforms() {
        val scene = Scene()
        scene.add(light(LightKinds.POINT) { transform.scale.set(0f) })
        repeat(SceneLighting.MAX_LIGHTS + 2) { scene.add(light(LightKinds.POINT)) }

        val lighting = SceneLighting.collect(SceneRenderView.of(scene), zZeroToOne = true)

        assertEquals(SceneLighting.MAX_LIGHTS, lighting.lights.size)
        assertEquals(SceneLighting.NO_SHADOW, lighting.shadowIndex)
    }

    @Test
    fun firstDirectionalLightCastsShadowsOnlyWhenEnabled() {
        val scene = Scene()
        scene.add(light(LightKinds.POINT))
        scene.add(light(LightKinds.DIRECTIONAL))
        scene.add(light(LightKinds.DIRECTIONAL))

        assertEquals(1, SceneLighting.collect(SceneRenderView.of(scene), zZeroToOne = false).shadowIndex)
        scene.settings = scene.settings.copy(shadows = false)
        assertEquals(SceneLighting.NO_SHADOW, SceneLighting.collect(SceneRenderView.of(scene), zZeroToOne = false).shadowIndex)
    }

    @Test
    fun shadowDepthUsesRequestedClipRange() {
        val direction = Vector3f(0f, -1f, 0f)
        val spawn = listOf(0f, 0f, 0f)
        val extent = 10f
        // The light eye sits 2·extent above the centre; the centre is at depth 2·extent of a 4·extent range.
        val center = Vector4f(0f, 0f, 0f, 1f)
        val vulkan = SceneLighting.shadowMatrix(direction, extent, spawn, zZeroToOne = true).transform(Vector4f(center))
        val openGl = SceneLighting.shadowMatrix(direction, extent, spawn, zZeroToOne = false).transform(Vector4f(center))

        assertTrue(vulkan.z in 0f..1f, "Vulkan depth ${vulkan.z} must be in [0, 1]")
        assertEquals(vulkan.z * 2f - 1f, openGl.z, 1e-4f)
    }

    @Test
    fun verticalLightUsesAlternateUpVector() {
        val matrix = SceneLighting.shadowMatrix(Vector3f(0f, -1f, 0f), 5f, listOf(0f, 0f, 0f), zZeroToOne = true)
        assertTrue(matrix.isFinite, "Straight-down light must not produce a degenerate look-at")
    }

    @Test
    fun lightColorIsLinearTimesIntensity() {
        val scene = Scene()
        scene.add(
            GameObject(null).also {
                it.components.add(Light(ComponentFile(type = ComponentTypes.LIGHT, color = listOf(1f, 0f, 0.5f), intensity = 2f)))
            },
        )
        val color =
            SceneLighting
                .collect(SceneRenderView.of(scene), zZeroToOne = true)
                .lights
                .single()
                .color
        assertEquals(2f, color.x, 1e-5f)
        assertEquals(0f, color.y, 1e-5f)
        assertEquals(SceneLighting.linear(0.5f) * 2f, color.z, 1e-5f)
    }
}
