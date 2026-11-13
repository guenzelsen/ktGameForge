package com.kotlin.game.engine.graphics.vulkan

import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkFormatProperties
import org.lwjgl.vulkan.VkImageCreateInfo
import org.lwjgl.vulkan.VkImageViewCreateInfo
import org.lwjgl.vulkan.VkMemoryAllocateInfo
import org.lwjgl.vulkan.VkMemoryRequirements
import org.lwjgl.vulkan.VkPhysicalDevice
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties

/** Owns a depth attachment shared by the prototype's single in-flight frame. */
internal class VulkanPrototypeDepth(
    private val device: VkDevice,
    physicalDevice: VkPhysicalDevice,
    width: Int,
    height: Int,
) : AutoCloseable {
    companion object {
        /** Depth attachment format; required by render passes created before any depth image exists. */
        const val FORMAT = VK10.VK_FORMAT_D32_SFLOAT
    }

    val format = FORMAT
    private var image = VK10.VK_NULL_HANDLE
    private var memory = VK10.VK_NULL_HANDLE
    var imageView = VK10.VK_NULL_HANDLE
        private set

    init {
        try {
            MemoryStack.stackPush().use { stack ->
                val formatProperties = VkFormatProperties.calloc(stack)
                VK10.vkGetPhysicalDeviceFormatProperties(physicalDevice, format, formatProperties)
                check(formatProperties.optimalTilingFeatures() and VK10.VK_FORMAT_FEATURE_DEPTH_STENCIL_ATTACHMENT_BIT != 0) {
                    "The Vulkan device does not support D32_SFLOAT depth attachments."
                }
                val imageInfo = VkImageCreateInfo.calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO)
                    .imageType(VK10.VK_IMAGE_TYPE_2D)
                    .format(format)
                    .mipLevels(1).arrayLayers(1)
                    .samples(VK10.VK_SAMPLE_COUNT_1_BIT)
                    .tiling(VK10.VK_IMAGE_TILING_OPTIMAL)
                    .usage(VK10.VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT)
                    .sharingMode(VK10.VK_SHARING_MODE_EXCLUSIVE)
                    .initialLayout(VK10.VK_IMAGE_LAYOUT_UNDEFINED)
                imageInfo.extent().set(width, height, 1)
                val output = stack.mallocLong(1)
                result(VK10.vkCreateImage(device, imageInfo, null, output), "create depth image")
                image = output[0]
                val requirements = VkMemoryRequirements.calloc(stack)
                VK10.vkGetImageMemoryRequirements(device, image, requirements)
                val memoryProperties = VkPhysicalDeviceMemoryProperties.calloc(stack)
                VK10.vkGetPhysicalDeviceMemoryProperties(physicalDevice, memoryProperties)
                val memoryType = (0 until memoryProperties.memoryTypeCount()).firstOrNull { index ->
                    requirements.memoryTypeBits() and (1 shl index) != 0 &&
                        memoryProperties.memoryTypes(index).propertyFlags() and VK10.VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT != 0
                } ?: error("No device-local Vulkan memory is available for the depth image.")
                val allocation = VkMemoryAllocateInfo.calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO)
                    .allocationSize(requirements.size())
                    .memoryTypeIndex(memoryType)
                result(VK10.vkAllocateMemory(device, allocation, null, output), "allocate depth memory")
                memory = output[0]
                result(VK10.vkBindImageMemory(device, image, memory, 0), "bind depth memory")
                val viewInfo = VkImageViewCreateInfo.calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO)
                    .image(image)
                    .viewType(VK10.VK_IMAGE_VIEW_TYPE_2D)
                    .format(format)
                viewInfo.subresourceRange().aspectMask(VK10.VK_IMAGE_ASPECT_DEPTH_BIT)
                    .baseMipLevel(0).levelCount(1).baseArrayLayer(0).layerCount(1)
                result(VK10.vkCreateImageView(device, viewInfo, null, output), "create depth image view")
                imageView = output[0]
            }
        } catch (error: Throwable) {
            close()
            throw error
        }
    }

    override fun close() {
        if (imageView != VK10.VK_NULL_HANDLE) VK10.vkDestroyImageView(device, imageView, null)
        if (image != VK10.VK_NULL_HANDLE) VK10.vkDestroyImage(device, image, null)
        if (memory != VK10.VK_NULL_HANDLE) VK10.vkFreeMemory(device, memory, null)
    }

    private fun result(code: Int, operation: String) {
        check(code == VK10.VK_SUCCESS) { "Could not $operation (VkResult $code)." }
    }
}
