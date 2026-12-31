package io.github.guenzelsen.ktGameForge.graphics.opengl

import org.lwjgl.opengl.GL30.*

/** Owns the editor viewport attachments; must be closed before the GL context. */
class ViewportTarget : AutoCloseable {
    private val framebuffer = glGenFramebuffers()
    val texture = glGenTextures()
    private val depth = glGenRenderbuffers()
    private var width = 0
    private var height = 0

    /** Activates this graphics resource for rendering. */
    fun bind(
        w: Int,
        h: Int,
    ) {
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer)
        if (w != width || h != height) {
            width = w
            height = h
            glBindTexture(GL_TEXTURE_2D, texture)
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0)
            glBindRenderbuffer(GL_RENDERBUFFER, depth)
            glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH24_STENCIL8, w, h)
            glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_STENCIL_ATTACHMENT, GL_RENDERBUFFER, depth)
            check(glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE) { "Incomplete editor viewport" }
            glBindTexture(GL_TEXTURE_2D, 0)
            glBindRenderbuffer(GL_RENDERBUFFER, 0)
        }
        glViewport(0, 0, w, h)
    }

    /** Restores the default graphics binding. */
    fun unbind() = glBindFramebuffer(GL_FRAMEBUFFER, 0)

    override fun close() {
        glDeleteRenderbuffers(depth)
        glDeleteTextures(texture)
        glDeleteFramebuffers(framebuffer)
    }
}
