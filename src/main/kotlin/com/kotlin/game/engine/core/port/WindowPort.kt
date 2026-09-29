package com.kotlin.game.engine.core.port

/** Window operations required by the application loop. */
interface WindowPort : AutoCloseable {
    fun onResize(action: (width: Int, height: Int) -> Unit)
    fun shouldClose(): Boolean
    fun requestClose()
    fun cancelClose() {}
    fun update()
    fun updateTitleWithFPS()
}
