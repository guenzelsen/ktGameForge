package io.github.guenzelsen.ktGameForge.graphics.port

import io.github.guenzelsen.ktGameForge.graphics.resource.TextureResource

/** Platform renderer used to start and submit ImGui frames. */
interface GuiBackend : AutoCloseable {
    /** Initializes after the ImGui context has been created. */
    fun initialize()

    /** Prepares platform and graphics state for a new frame. */
    fun beginFrame()

    /** Submits the completed ImGui draw data. */
    fun render()

    /** Displays an offscreen scene image in the current ImGui window. */
    fun image(
        surface: ViewportSurface,
        width: Float,
        height: Float,
    )

    /** Displays a backend texture without exposing its API handle to editor code. */
    fun image(
        texture: TextureResource,
        width: Float,
        height: Float,
    )
}
