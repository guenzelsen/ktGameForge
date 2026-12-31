package io.github.guenzelsen.ktGameForge.graphics.vulkan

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
    /** Above 1, the pass draws into multisampled attachments and resolves into the sampled image. */
    samples: Int = 1,
) : AutoCloseable {
    private var color: VulkanPrototypeSurface? = null
    private var depth: VulkanDepthImage? = null
    private var multisample: VulkanMultisampleImage? = null
    var framebuffer = VK10.VK_NULL_HANDLE
        private set

    val image: Long get() = checkNotNull(color).image
    val imageView: Long get() = checkNotNull(color).imageView
    val sampler: Long get() = checkNotNull(color).sampler

    init {
        require(width > 0 && height > 0) { "Viewport target dimensions must be positive." }
        try {
            color = VulkanPrototypeSurface(device, physicalDevice, format, width, height)
            depth = VulkanDepthImage(device, physicalDevice, depthFormat, width, height, samples = samples)
            if (samples > 1) multisample = VulkanMultisampleImage(device, physicalDevice, format, width, height, samples)
            MemoryStack.stackPush().use { stack ->
                val resolved = checkNotNull(color).imageView
                val depthView = checkNotNull(depth).imageView
                // The order matches the scene render pass: drawn colour, depth, then the resolve target.
                val attachments = multisample?.let { stack.longs(it.imageView, depthView, resolved) } ?: stack.longs(resolved, depthView)
                val info =
                    VkFramebufferCreateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO)
                        .renderPass(renderPass)
                        .pAttachments(attachments)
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
        multisample?.close()
        multisample = null
    }
}
