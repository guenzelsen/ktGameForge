package io.github.guenzelsen.ktGameForge.graphics.vulkan

import io.github.guenzelsen.ktGameForge.graphics.port.LightSource
import io.github.guenzelsen.ktGameForge.graphics.port.RenderScene
import io.github.guenzelsen.ktGameForge.graphics.port.RenderSettings
import io.github.guenzelsen.ktGameForge.graphics.port.Renderable
import io.github.guenzelsen.ktGameForge.graphics.resource.SkyboxResource

/** A fixed [RenderScene] for the Vulkan probe, which draws without the scene model. */
internal class ProbeScene(
    override val renderables: List<Renderable>,
    override val lights: List<LightSource>,
) : RenderScene {
    override val skybox: SkyboxResource? = null

    // Same values as a default scene, so the probe renders with the shadow pass like before.
    override val settings =
        RenderSettings(shadows = true, shadowResolution = 2048, shadowBias = 0.002f, shadowExtent = 25f, shadowFocus = listOf(0f, 1.8f, 6f))
}
