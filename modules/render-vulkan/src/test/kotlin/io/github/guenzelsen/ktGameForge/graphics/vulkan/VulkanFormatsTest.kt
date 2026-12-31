package io.github.guenzelsen.ktGameForge.graphics.vulkan

import org.lwjgl.vulkan.VK10
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VulkanFormatsTest {
    @Test
    fun hardwareSrgbFormatsArePreferredForPresentation() {
        assertTrue(VulkanFormats.isSrgb(VulkanFormats.PREFERRED_PRESENT_FORMATS.first()))
        assertEquals(VK10.VK_FORMAT_B8G8R8A8_UNORM, VulkanFormats.PREFERRED_PRESENT_FORMATS[2])
    }

    @Test
    fun unormFallbackIsCapturableButNotHardwareEncoded() {
        assertFalse(VulkanFormats.isSrgb(VK10.VK_FORMAT_B8G8R8A8_UNORM))
        assertTrue(VulkanFormats.isCapturable(VK10.VK_FORMAT_B8G8R8A8_UNORM))
        assertTrue(VulkanFormats.isBgra(VK10.VK_FORMAT_B8G8R8A8_UNORM))
        assertFalse(VulkanFormats.isBgra(VK10.VK_FORMAT_R8G8B8A8_SRGB))
    }

    @Test
    fun sceneTargetUsesSrgbEncoding() {
        assertTrue(VulkanFormats.isSrgb(VulkanFormats.SCENE_FORMAT))
        assertFalse(VulkanFormats.isCapturable(VK10.VK_FORMAT_A2B10G10R10_UNORM_PACK32))
    }

    @Test
    fun depthStencilFallsBackToD24WhenD32StencilIsUnsupported() {
        assertEquals(VK10.VK_FORMAT_D32_SFLOAT_S8_UINT, VulkanFormats.chooseDepthStencil { true })
        assertEquals(
            VK10.VK_FORMAT_D24_UNORM_S8_UINT,
            VulkanFormats.chooseDepthStencil { it == VK10.VK_FORMAT_D24_UNORM_S8_UINT },
        )
        assertFailsWith<IllegalStateException> { VulkanFormats.chooseDepthStencil { false } }
    }
}
