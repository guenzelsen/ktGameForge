package com.kotlin.game.engine.graphics.vulkan

import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkFramebufferCreateInfo
import org.lwjgl.vulkan.VkPhysicalDevice

/** Owns the size-dependent scene colour image, depth-stencil image, and framebuffer for one viewport size. */
internal class VulkanViewportTarget(
    private val device: VkDevice,
    physicalDevice: VkPhysicalDevice,
    renderPass: Long,
    format: Int,
    depthFormat: Int,
    val width: Int,
    val height: Int,
) : AutoCloseable {
    private var color: VulkanPrototypeSurface? = null
    private var depth: VulkanDepthImage? = null
    var framebuffer = VK10.VK_NULL_HANDLE
        private set

    val image: Long get() = checkNotNull(color).image
    val imageView: Long get() = checkNotNull(color).imageView
    val sampler: Long get() = checkNotNull(color).sampler

    init {
        require(width > 0 && height > 0) { "Viewport target dimensions must be positive." }
        try {
            color = VulkanPrototypeSurface(device, physicalDevice, format, width, height)
            depth = VulkanDepthImage(device, physicalDevice, depthFormat, width, height)
            MemoryStack.stackPush().use { stack ->
                val info =
                    VkFramebufferCreateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO)
                        .renderPass(renderPass)
                        .pAttachments(stack.longs(checkNotNull(color).imageView, checkNotNull(depth).imageView))
                        .width(width)
                        .height(height)
                        .layers(1)
                val output = stack.mallocLong(1)
                check(VK10.vkCreateFramebuffer(device, info, null, output) == VK10.VK_SUCCESS) {
                    "Could not create viewport framebuffer."
                }
                framebuffer = output[0]
            }
        } catch (error: Throwable) {
            close()
            throw error
        }
    }

    override fun close() {
        if (framebuffer != VK10.VK_NULL_HANDLE) VK10.vkDestroyFramebuffer(device, framebuffer, null)
        framebuffer = VK10.VK_NULL_HANDLE
        color?.close()
        color = null
        depth?.close()
        depth = null
    }
}
