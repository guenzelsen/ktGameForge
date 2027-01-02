package io.github.guenzelsen.ktGameForge.graphics.vulkan

import io.github.guenzelsen.ktGameForge.graphics.SceneLighting
import org.joml.Matrix4f
import org.joml.Vector3f

/**
 * Everything one recorded scene pass needs, collected on the CPU before command recording.
 *
 * [shadowDraws] are not frustum culled, because casters outside the view still throw visible shadows. [outline] meshes
 * are drawn after the scene with the stencil silhouette technique.
 */
internal data class VulkanSceneFrame(
    val viewProjection: Matrix4f,
    /** Projection times the rotation-only view, for the skybox. */
    val skyViewProjection: Matrix4f,
    val viewPosition: Vector3f,
    val lighting: SceneLighting?,
    val shadowBias: Float,
    val shadowResolution: Int,
    val draws: List<VulkanMeshDraw>,
    val shadowDraws: List<VulkanMeshDraw>,
    val skybox: VulkanSkybox? = null,
    val outline: List<VulkanMeshDraw> = emptyList(),
    val fog: Fog = Fog.NONE,
) {
    /** True when the shadow pass must render casters into the shadow map. */
    val castsShadows: Boolean get() = lighting != null && lighting.shadowIndex != SceneLighting.NO_SHADOW

    /** Distance fog: [color] is sRGB; fog applies only when [enabled]. */
    data class Fog(
        val enabled: Boolean,
        val color: List<Float>,
        val start: Float,
        val end: Float,
    ) {
        companion object {
            val NONE = Fog(false, listOf(0f, 0f, 0f), 0f, 1f)
        }
    }
}
