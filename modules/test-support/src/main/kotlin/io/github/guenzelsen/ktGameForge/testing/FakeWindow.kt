package io.github.guenzelsen.ktGameForge.testing

import io.github.guenzelsen.ktGameForge.platform.api.WindowPort

/** A [WindowPort] without a window that records the display settings it was given. */
class FakeWindow : WindowPort {
    var vsync: Boolean? = null
        private set
    var fullscreen: Boolean? = null
        private set
    private var closing = false

    override fun onResize(action: (width: Int, height: Int) -> Unit) = Unit

    override fun shouldClose() = closing

    override fun requestClose() {
        closing = true
    }

    override fun present() = Unit

    override fun pollEvents() = Unit

    override fun updateTitleWithFPS() = Unit

    override fun setVsync(enabled: Boolean) {
        vsync = enabled
    }

    override fun setFullscreen(enabled: Boolean) {
        fullscreen = enabled
    }

    override fun close() = Unit
}
