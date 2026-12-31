package io.github.guenzelsen.ktGameForge.graphics.vulkan

import java.nio.ByteBuffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VulkanMipBlitTest {
    @Test
    fun `level count reaches one texel along the longer side`() {
        assertEquals(1, VulkanMipBlit.levelCount(1, 1))
        assertEquals(13, VulkanMipBlit.levelCount(4096, 4096))
        assertEquals(9, VulkanMipBlit.levelCount(300, 7))
    }

    @Test
    fun `any transparency keeps an image off the blit path`() {
        val opaque = byteArrayOf(0, 0, 0, -1, 9, 9, 9, -1)
        val cutOut = byteArrayOf(0, 0, 0, -1, 9, 9, 9, 0)

        assertTrue(VulkanMipBlit.isOpaque(ByteBuffer.wrap(opaque)))
        assertFalse(VulkanMipBlit.isOpaque(ByteBuffer.wrap(cutOut)))
    }
}
