package io.github.guenzelsen.ktGameForge.graphics.vulkan

import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkFramebufferCreateInfo
import org.lwjgl.vulkan.VkPhysicalDevice
import org.lwjgl.vulkan.VkSamplerCreateInfo

/**
 * Owns one square directional shadow map: a sampled depth image, its framebuffer, and a sampler.
 *
 * Like the OpenGL shadow map, lookups outside the map read the opaque white border and are therefore lit.
 */
internal class VulkanShadowMap(
    private val device: VkDevice,
    physicalDevice: VkPhysicalDevice,
    renderPass: Long,
    val resolution: Int,
) : AutoCloseable {
    private var depth: VulkanDepthImage? = null
    var framebuffer = VK10.VK_NULL_HANDLE
        private set
    var sampler = VK10.VK_NULL_HANDLE
        private set
    val imageView: Long get() = checkNotNull(depth).sampleView

    init {
        try {
            depth = VulkanDepthImage(device, physicalDevice, VulkanFormats.SHADOW_FORMAT, resolution, resolution, sampled = true)
            MemoryStack.stackPush().use { stack ->
                val output = stack.mallocLong(1)
                val framebufferInfo =
                    VkFramebufferCreateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO)
                        .renderPass(renderPass)
                        .pAttachments(stack.longs(checkNotNull(depth).imageView))
                        .width(resolution)
                        .height(resolution)
                        .layers(1)
                result(VK10.vkCreateFramebuffer(device, framebufferInfo, null, output), "create shadow framebuffer")
                framebuffer = output[0]
                val samplerInfo =
                    VkSamplerCreateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO)
                        .magFilter(VK10.VK_FILTER_NEAREST)
                        .minFilter(VK10.VK_FILTER_NEAREST)
                        .mipmapMode(VK10.VK_SAMPLER_MIPMAP_MODE_NEAREST)
                        .addressModeU(VK10.VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_BORDER)
                        .addressModeV(VK10.VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_BORDER)
                        .addressModeW(VK10.VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_BORDER)
                        .borderColor(VK10.VK_BORDER_COLOR_FLOAT_OPAQUE_WHITE)
                        .maxLod(0f)
                result(VK10.vkCreateSampler(device, samplerInfo, null, output), "create shadow sampler")
                sampler = output[0]
            }
        } catch (error: Throwable) {
            close()
            throw error
        }
    }

    override fun close() {
        if (sampler != VK10.VK_NULL_HANDLE) VK10.vkDestroySampler(device, sampler, null)
        if (framebuffer != VK10.VK_NULL_HANDLE) VK10.vkDestroyFramebuffer(device, framebuffer, null)
        depth?.close()
        depth = null
        sampler = VK10.VK_NULL_HANDLE
        framebuffer = VK10.VK_NULL_HANDLE
    }

    private fun result(
        code: Int,
        operation: String,
    ) {
        check(code == VK10.VK_SUCCESS) { "Could not $operation (VkResult $code)." }
    }
}
