package io.github.guenzelsen.ktGameForge.graphics.vulkan

import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkImageCreateInfo
import org.lwjgl.vulkan.VkImageViewCreateInfo
import org.lwjgl.vulkan.VkPhysicalDevice

/** Owns the multisampled colour attachment of the scene pass; only its resolved copy is ever read. */
internal class VulkanMultisampleImage(
    private val device: VkDevice,
    physicalDevice: VkPhysicalDevice,
    format: Int,
    width: Int,
    height: Int,
    samples: Int,
) : AutoCloseable {
    private var image = VK10.VK_NULL_HANDLE
    private var memory = VK10.VK_NULL_HANDLE
    var imageView = VK10.VK_NULL_HANDLE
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
                        .samples(samples)
                        .tiling(VK10.VK_IMAGE_TILING_OPTIMAL)
                        .usage(VK10.VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT or VK10.VK_IMAGE_USAGE_TRANSIENT_ATTACHMENT_BIT)
                        .sharingMode(VK10.VK_SHARING_MODE_EXCLUSIVE)
                        .initialLayout(VK10.VK_IMAGE_LAYOUT_UNDEFINED)
                imageInfo.extent().set(width, height, 1)
                val output = stack.mallocLong(1)
                check(VK10.vkCreateImage(device, imageInfo, null, output) == VK10.VK_SUCCESS) {
                    "Could not create multisample image."
                }
                image = output[0]
                memory = VulkanMemory.bindImage(device, physicalDevice, image, VK10.VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT, stack)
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
                check(VK10.vkCreateImageView(device, viewInfo, null, output) == VK10.VK_SUCCESS) {
                    "Could not create multisample image view."
                }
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
        imageView = VK10.VK_NULL_HANDLE
        image = VK10.VK_NULL_HANDLE
        memory = VK10.VK_NULL_HANDLE
    }
}
