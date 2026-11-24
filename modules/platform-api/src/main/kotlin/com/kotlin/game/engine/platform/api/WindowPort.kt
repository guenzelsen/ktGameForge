package com.kotlin.game.engine.platform.api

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
}
