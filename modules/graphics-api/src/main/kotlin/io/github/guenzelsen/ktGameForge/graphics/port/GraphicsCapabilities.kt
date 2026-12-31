package io.github.guenzelsen.ktGameForge.graphics.port

/** Renderer features the editor checks before showing the matching controls. */
data class GraphicsCapabilities(
    val shadows: Boolean = true,
    val selectionOutline: Boolean = true,
    val shaderReload: Boolean = true,
    val frustumCulling: Boolean = true,
    val fog: Boolean = true,
) {
    companion object {
        val OPENGL = GraphicsCapabilities()
    }
}
