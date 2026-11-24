package com.kotlin.game.engine.graphics.vulkan

import com.kotlin.game.engine.graphics.port.LightSource
import com.kotlin.game.engine.graphics.port.RenderScene
import com.kotlin.game.engine.graphics.port.RenderSettings
import com.kotlin.game.engine.graphics.port.Renderable
import com.kotlin.game.engine.graphics.resource.SkyboxResource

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
