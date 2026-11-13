package com.kotlin.game.engine.graphics.vulkan

import org.lwjgl.vulkan.VK10

/** Colour-format facts shared by presentation, the GUI shader, and PNG capture. */
internal object VulkanFormats {
    /** Offscreen scene format; sRGB so linear shading is encoded once and decoded when sampled. */
    const val SCENE_FORMAT = VK10.VK_FORMAT_R8G8B8A8_SRGB

    private val SRGB_FORMATS = setOf(VK10.VK_FORMAT_B8G8R8A8_SRGB, VK10.VK_FORMAT_R8G8B8A8_SRGB)
    private val BGRA_FORMATS = setOf(VK10.VK_FORMAT_B8G8R8A8_SRGB, VK10.VK_FORMAT_B8G8R8A8_UNORM)
    private val CAPTURE_FORMATS = SRGB_FORMATS + setOf(VK10.VK_FORMAT_B8G8R8A8_UNORM, VK10.VK_FORMAT_R8G8B8A8_UNORM)

    /** Swapchain formats in preference order; the hardware sRGB encode is preferred over shader encoding. */
    val PREFERRED_PRESENT_FORMATS = listOf(
        VK10.VK_FORMAT_B8G8R8A8_SRGB,
        VK10.VK_FORMAT_R8G8B8A8_SRGB,
        VK10.VK_FORMAT_B8G8R8A8_UNORM,
        VK10.VK_FORMAT_R8G8B8A8_UNORM,
    )

    /** True when the hardware converts shader output from linear to sRGB on write. */
    fun isSrgb(format: Int) = format in SRGB_FORMATS

    /** True when the first byte of a texel is blue. */
    fun isBgra(format: Int) = format in BGRA_FORMATS

    /** True for eight-bit RGBA/BGRA formats whose stored bytes are sRGB-encoded and PNG-ready. */
    fun isCapturable(format: Int) = format in CAPTURE_FORMATS
}
