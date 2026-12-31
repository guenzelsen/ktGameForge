package io.github.guenzelsen.ktGameForge.graphics.opengl

import org.lwjgl.opengl.GL30.*

/**
 * The sRGB colour, depth and stencil buffers the scene is drawn into before being copied to the window or editor
 * framebuffer. Being sRGB, blending and the multisample resolve happen in linear light, as in the Vulkan backend.
 * Allocated on first use and whenever the size or sample count changes.
 */
internal class SceneTarget : AutoCloseable {
    private var framebuffer = 0
    private var resolveFramebuffer = 0
    private var color = 0
    private var depth = 0
    private var resolveColor = 0
    private var width = 0
    private var height = 0
    private var samples = 0

    /** Makes this target current with a viewport covering it. [sampleCount] 1 turns multisampling off. */
    fun bind(
        w: Int,
        h: Int,
        sampleCount: Int,
    ) {
        if (w != width || h != height || sampleCount != samples) allocate(w, h, sampleCount)
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer)
        glViewport(0, 0, w, h)
    }

    /**
     * Switches an allocated target to [sampleCount] right away. If that fails, it throws and the next [bind] allocates
     * the target again.
     */
    fun resample(sampleCount: Int) {
        if (framebuffer == 0 || sampleCount == samples) return
        val bound = glGetInteger(GL_FRAMEBUFFER_BINDING)
        try {
            allocate(width, height, sampleCount)
        } finally {
            glBindFramebuffer(GL_FRAMEBUFFER, bound)
        }
    }

    /**
     * Copies the encoded image into the [target] framebuffer at [viewport] (x, y, width, height) and makes it
     * current again, resolving the samples first. Leaves sRGB encoding disabled.
     */
    fun present(
        target: Int,
        viewport: IntArray,
    ) {
        var source = framebuffer
        if (samples > 1) {
            glEnable(GL_FRAMEBUFFER_SRGB)
            glBindFramebuffer(GL_READ_FRAMEBUFFER, framebuffer)
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, resolveFramebuffer)
            glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL_COLOR_BUFFER_BIT, GL_NEAREST)
            source = resolveFramebuffer
        }
        // The target's colours are sRGB bytes in a plain format, so they are copied unconverted.
        glDisable(GL_FRAMEBUFFER_SRGB)
        glBindFramebuffer(GL_READ_FRAMEBUFFER, source)
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, target)
        val (x, y) = viewport
        glBlitFramebuffer(0, 0, width, height, x, y, x + width, y + height, GL_COLOR_BUFFER_BIT, GL_NEAREST)
        glBindFramebuffer(GL_FRAMEBUFFER, target)
        glViewport(x, y, viewport[2], viewport[3])
    }

    private fun allocate(
        w: Int,
        h: Int,
        sampleCount: Int,
    ) {
        release()
        try {
            create(w, h, sampleCount)
        } catch (error: IllegalStateException) {
            release()
            // Running out of memory also sets the error flag, which is handled by throwing.
            while (glGetError() != GL_NO_ERROR) {
                // Drain the flag.
            }
            throw error
        }
        width = w
        height = h
        samples = sampleCount
    }

    private fun create(
        w: Int,
        h: Int,
        sampleCount: Int,
    ) {
        // Zero samples allocates an ordinary renderbuffer.
        val storageSamples = if (sampleCount > 1) sampleCount else 0
        color = renderbuffer(GL_SRGB8_ALPHA8, w, h, storageSamples)
        depth = renderbuffer(GL_DEPTH24_STENCIL8, w, h, storageSamples)
        framebuffer = glGenFramebuffers()
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer)
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_RENDERBUFFER, color)
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_STENCIL_ATTACHMENT, GL_RENDERBUFFER, depth)
        check(glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE) { "Incomplete scene framebuffer" }
        if (sampleCount > 1) {
            resolveColor = renderbuffer(GL_SRGB8_ALPHA8, w, h, 0)
            resolveFramebuffer = glGenFramebuffers()
            glBindFramebuffer(GL_FRAMEBUFFER, resolveFramebuffer)
            glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_RENDERBUFFER, resolveColor)
            check(glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE) { "Incomplete resolve framebuffer" }
        }
    }

    private fun renderbuffer(
        format: Int,
        w: Int,
        h: Int,
        sampleCount: Int,
    ): Int {
        val buffer = glGenRenderbuffers()
        glBindRenderbuffer(GL_RENDERBUFFER, buffer)
        glRenderbufferStorageMultisample(GL_RENDERBUFFER, sampleCount, format, w, h)
        glBindRenderbuffer(GL_RENDERBUFFER, 0)
        return buffer
    }

    private fun release() {
        if (framebuffer == 0) return
        glDeleteFramebuffers(framebuffer)
        glDeleteFramebuffers(resolveFramebuffer)
        glDeleteRenderbuffers(color)
        glDeleteRenderbuffers(depth)
        glDeleteRenderbuffers(resolveColor)
        framebuffer = 0
        resolveFramebuffer = 0
        resolveColor = 0
        width = 0
        height = 0
        samples = 0
    }

    override fun close() = release()
}
