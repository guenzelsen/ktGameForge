package io.github.guenzelsen.ktGameForge.graphics.port

import io.github.guenzelsen.ktGameForge.graphics.resource.SkyboxResource

/** Read-only description of what to draw. Renderers depend on this instead of the scene model. */
interface RenderScene {
    /** Meshes with a material, in scene order. */
    val renderables: List<Renderable>

    /** Authored lights in scene order. */
    val lights: List<LightSource>

    /** The skybox to draw behind the scene, or null. */
    val skybox: SkyboxResource?

    val settings: RenderSettings
}
