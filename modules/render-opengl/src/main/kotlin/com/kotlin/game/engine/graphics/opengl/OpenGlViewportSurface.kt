package com.kotlin.game.engine.graphics.opengl

import com.kotlin.game.engine.graphics.port.ViewportSurface

/** OpenGL framebuffer exposed through the editor viewport port. */
class OpenGlViewportSurface : ViewportSurface {
    private val target = ViewportTarget()
    val textureId: Int get() = target.texture

    override fun bind(
        width: Int,
        height: Int,
    ) = target.bind(width, height)

    override fun unbind() = target.unbind()

    override fun close() = target.close()
}
