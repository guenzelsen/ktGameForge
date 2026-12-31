package io.github.guenzelsen.ktGameForge.platform.api

/** Window operations required by the application loop. */
interface WindowPort : AutoCloseable {
    fun onResize(action: (width: Int, height: Int) -> Unit)

    fun shouldClose(): Boolean

    fun requestClose()

    fun cancelClose() {}

    /** Presents rendered work for the current frame. */
    fun present()

    /** Processes pending window and input events. */
    fun pollEvents()

    fun updateTitleWithFPS()

    /** Synchronizes presentation with the display refresh when [enabled]; may take effect on the next frame. */
    fun setVsync(enabled: Boolean)

    /** Switches between a monitor-filling window and the previous windowed position and size. */
    fun setFullscreen(enabled: Boolean)
}
