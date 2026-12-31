package io.github.guenzelsen.ktGameForge.graphics.vulkan

import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkFormatProperties
import org.lwjgl.vulkan.VkImageCreateInfo
import org.lwjgl.vulkan.VkImageViewCreateInfo
import org.lwjgl.vulkan.VkPhysicalDevice

/**
 * Owns a depth or depth-stencil attachment image and its view.
 *
 * Stencil formats get a view covering both aspects, as framebuffer attachments require. A [sampled] image can be
 * read by shaders through its depth-only [sampleView].
 */
internal class VulkanDepthImage(
    private val device: VkDevice,
    physicalDevice: VkPhysicalDevice,
    val format: Int,
    val width: Int,
    val height: Int,
    sampled: Boolean = false,
    samples: Int = VK10.VK_SAMPLE_COUNT_1_BIT,
) : AutoCloseable {
    companion object {
        /** True when [format] carries a stencil aspect. */
        fun hasStencil(format: Int) =
            format == VK10.VK_FORMAT_D32_SFLOAT_S8_UINT ||
                format == VK10.VK_FORMAT_D24_UNORM_S8_UINT ||
                format == VK10.VK_FORMAT_D16_UNORM_S8_UINT ||
                format == VK10.VK_FORMAT_S8_UINT

        /** True when [physicalDevice] can use [format] as an optimal-tiling depth attachment. */
        fun supportsAttachment(
            physicalDevice: VkPhysicalDevice,
            format: Int,
        ): Boolean =
            MemoryStack.stackPush().use { stack ->
                val properties = VkFormatProperties.calloc(stack)
                VK10.vkGetPhysicalDeviceFormatProperties(physicalDevice, format, properties)
                properties.optimalTilingFeatures() and VK10.VK_FORMAT_FEATURE_DEPTH_STENCIL_ATTACHMENT_BIT != 0
            }
    }

    var image = VK10.VK_NULL_HANDLE
        private set
    private var memory = VK10.VK_NULL_HANDLE

    /** Attachment view including every aspect of [format]. */
    var imageView = VK10.VK_NULL_HANDLE
        private set

    /** Depth-only view for sampling; equals [imageView] for depth-only formats. */
    var sampleView = VK10.VK_NULL_HANDLE
        private set

    init {
        try {
            require(width > 0 && height > 0) { "Depth image dimensions must be positive." }
            check(supportsAttachment(physicalDevice, format)) { "The Vulkan device does not support depth format $format attachments." }
            MemoryStack.stackPush().use { stack ->
                val usage = VK10.VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT or (if (sampled) VK10.VK_IMAGE_USAGE_SAMPLED_BIT else 0)
                val imageInfo =
                    VkImageCreateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO)
                        .imageType(VK10.VK_IMAGE_TYPE_2D)
                        .format(format)
                        .mipLevels(1)
                        .arrayLayers(1)
                        .samples(samples)
                        .tiling(VK10.VK_IMAGE_TILING_OPTIMAL)
                        .usage(usage)
                        .sharingMode(VK10.VK_SHARING_MODE_EXCLUSIVE)
                        .initialLayout(VK10.VK_IMAGE_LAYOUT_UNDEFINED)
                imageInfo.extent().set(width, height, 1)
                val output = stack.mallocLong(1)
                result(VK10.vkCreateImage(device, imageInfo, null, output), "create depth image")
                image = output[0]
                memory = VulkanMemory.bindImage(device, physicalDevice, image, VK10.VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT, stack)
                val aspects = VK10.VK_IMAGE_ASPECT_DEPTH_BIT or (if (hasStencil(format)) VK10.VK_IMAGE_ASPECT_STENCIL_BIT else 0)
                imageView = createView(aspects, stack)
                sampleView = if (sampled && hasStencil(format)) createView(VK10.VK_IMAGE_ASPECT_DEPTH_BIT, stack) else imageView
            }
        } catch (error: Throwable) {
            close()
            throw error
        }
    }

    private fun createView(
        aspects: Int,
        stack: MemoryStack,
    ): Long {
        val viewInfo =
            VkImageViewCreateInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO)
                .image(image)
                .viewType(VK10.VK_IMAGE_VIEW_TYPE_2D)
                .format(format)
        viewInfo
            .subresourceRange()
            .aspectMask(aspects)
            .baseMipLevel(0)
            .levelCount(1)
            .baseArrayLayer(0)
            .layerCount(1)
        val output = stack.mallocLong(1)
        result(VK10.vkCreateImageView(device, viewInfo, null, output), "create depth image view")
        return output[0]
    }

    override fun close() {
        if (sampleView != VK10.VK_NULL_HANDLE && sampleView != imageView) VK10.vkDestroyImageView(device, sampleView, null)
        if (imageView != VK10.VK_NULL_HANDLE) VK10.vkDestroyImageView(device, imageView, null)
        if (image != VK10.VK_NULL_HANDLE) VK10.vkDestroyImage(device, image, null)
        if (memory != VK10.VK_NULL_HANDLE) VK10.vkFreeMemory(device, memory, null)
        sampleView = VK10.VK_NULL_HANDLE
        imageView = VK10.VK_NULL_HANDLE
        image = VK10.VK_NULL_HANDLE
        memory = VK10.VK_NULL_HANDLE
    }

    private fun result(
        code: Int,
        operation: String,
    ) {
        check(code == VK10.VK_SUCCESS) { "Could not $operation (VkResult $code)." }
    }
}
