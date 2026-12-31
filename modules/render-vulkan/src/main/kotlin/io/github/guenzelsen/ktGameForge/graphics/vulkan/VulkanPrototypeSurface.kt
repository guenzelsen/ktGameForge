package io.github.guenzelsen.ktGameForge.graphics.vulkan

import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkImageCreateInfo
import org.lwjgl.vulkan.VkImageViewCreateInfo
import org.lwjgl.vulkan.VkMemoryAllocateInfo
import org.lwjgl.vulkan.VkMemoryRequirements
import org.lwjgl.vulkan.VkPhysicalDevice
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties
import org.lwjgl.vulkan.VkSamplerCreateInfo

/** Owns a color attachment that is sampled by the prototype ImGui viewport. */
internal class VulkanPrototypeSurface(
    private val device: VkDevice,
    physicalDevice: VkPhysicalDevice,
    format: Int,
    width: Int,
    height: Int,
) : AutoCloseable {
    var image = VK10.VK_NULL_HANDLE
        private set
    private var memory = VK10.VK_NULL_HANDLE
    var imageView = VK10.VK_NULL_HANDLE
        private set
    var sampler = VK10.VK_NULL_HANDLE
        private set

    init {
        try {
            MemoryStack.stackPush().use { stack ->
                val imageInfo =
                    VkImageCreateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO)
                        .imageType(VK10.VK_IMAGE_TYPE_2D)
                        .format(format)
                        .mipLevels(1)
                        .arrayLayers(1)
                        .samples(VK10.VK_SAMPLE_COUNT_1_BIT)
                        .tiling(VK10.VK_IMAGE_TILING_OPTIMAL)
                        .usage(
                            VK10.VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT or VK10.VK_IMAGE_USAGE_SAMPLED_BIT or
                                VK10.VK_IMAGE_USAGE_TRANSFER_SRC_BIT,
                        ).sharingMode(VK10.VK_SHARING_MODE_EXCLUSIVE)
                        .initialLayout(VK10.VK_IMAGE_LAYOUT_UNDEFINED)
                imageInfo.extent().set(width, height, 1)
                val output = stack.mallocLong(1)
                result(VK10.vkCreateImage(device, imageInfo, null, output), "create offscreen color image")
                image = output[0]
                val requirements = VkMemoryRequirements.calloc(stack)
                VK10.vkGetImageMemoryRequirements(device, image, requirements)
                val properties = VkPhysicalDeviceMemoryProperties.calloc(stack)
                VK10.vkGetPhysicalDeviceMemoryProperties(physicalDevice, properties)
                val type =
                    (0 until properties.memoryTypeCount()).firstOrNull { index ->
                        requirements.memoryTypeBits() and (1 shl index) != 0 &&
                            properties.memoryTypes(index).propertyFlags() and VK10.VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT != 0
                    } ?: error("No device-local Vulkan memory is available for the offscreen image.")
                val allocation =
                    VkMemoryAllocateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO)
                        .allocationSize(requirements.size())
                        .memoryTypeIndex(type)
                result(VK10.vkAllocateMemory(device, allocation, null, output), "allocate offscreen color memory")
                memory = output[0]
                result(VK10.vkBindImageMemory(device, image, memory, 0), "bind offscreen color memory")
                val viewInfo =
                    VkImageViewCreateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO)
                        .image(image)
                        .viewType(VK10.VK_IMAGE_VIEW_TYPE_2D)
                        .format(format)
                viewInfo
                    .subresourceRange()
                    .aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT)
                    .baseMipLevel(0)
                    .levelCount(1)
                    .baseArrayLayer(0)
                    .layerCount(1)
                result(VK10.vkCreateImageView(device, viewInfo, null, output), "create offscreen color image view")
                imageView = output[0]
                val samplerInfo =
                    VkSamplerCreateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO)
                        .magFilter(VK10.VK_FILTER_LINEAR)
                        .minFilter(VK10.VK_FILTER_LINEAR)
                        .mipmapMode(VK10.VK_SAMPLER_MIPMAP_MODE_NEAREST)
                        .addressModeU(VK10.VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE)
                        .addressModeV(VK10.VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE)
                        .addressModeW(VK10.VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE)
                        .maxLod(0f)
                result(VK10.vkCreateSampler(device, samplerInfo, null, output), "create offscreen image sampler")
                sampler = output[0]
            }
        } catch (error: Throwable) {
            close()
            throw error
        }
    }

    override fun close() {
        if (sampler != VK10.VK_NULL_HANDLE) VK10.vkDestroySampler(device, sampler, null)
        if (imageView != VK10.VK_NULL_HANDLE) VK10.vkDestroyImageView(device, imageView, null)
        if (image != VK10.VK_NULL_HANDLE) VK10.vkDestroyImage(device, image, null)
        if (memory != VK10.VK_NULL_HANDLE) VK10.vkFreeMemory(device, memory, null)
    }

    private fun result(
        code: Int,
        operation: String,
    ) {
        check(code == VK10.VK_SUCCESS) { "Could not $operation (VkResult $code)." }
    }
}
