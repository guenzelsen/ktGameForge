package io.github.guenzelsen.ktGameForge.graphics.port

/** Offscreen scene image that the editor can display. */
interface ViewportSurface : AutoCloseable {
    /** Begins drawing into this surface at the requested size. */
    fun bind(
        width: Int,
        height: Int,
    )

    /** Returns drawing to the window framebuffer. */
    fun unbind()
}
