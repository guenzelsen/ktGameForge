package io.github.guenzelsen.ktGameForge.graphics.opengl

import org.lwjgl.opengl.GL30.*

/** Owns the depth target for shadow rendering. */
class ShadowMap : AutoCloseable {
    private val framebuffer = glGenFramebuffers()
    val texture = glGenTextures()
    private var resolution = 0

    /** Activates this graphics resource for rendering. */
    fun bind(size: Int) {
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer)
        if (resolution != size) {
            glBindTexture(GL_TEXTURE_2D, texture)
            glTexImage2D(GL_TEXTURE_2D, 0, GL_DEPTH_COMPONENT24, size, size, 0, GL_DEPTH_COMPONENT, GL_FLOAT, 0L)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_BORDER)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_BORDER)
            glTexParameterfv(GL_TEXTURE_2D, GL_TEXTURE_BORDER_COLOR, floatArrayOf(1f, 1f, 1f, 1f))
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, texture, 0)
            glDrawBuffer(GL_NONE)
            glReadBuffer(GL_NONE)
            check(glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE) { "Incomplete shadow framebuffer" }
            resolution = size
        }
        glViewport(0, 0, size, size)
        glClear(GL_DEPTH_BUFFER_BIT)
    }

    override fun close() {
        glDeleteFramebuffers(framebuffer)
        glDeleteTextures(texture)
    }
}
