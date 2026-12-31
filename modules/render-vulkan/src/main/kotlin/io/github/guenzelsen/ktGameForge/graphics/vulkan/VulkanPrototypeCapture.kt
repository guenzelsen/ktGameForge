package io.github.guenzelsen.ktGameForge.graphics.vulkan

import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkBufferCreateInfo
import org.lwjgl.vulkan.VkBufferImageCopy
import org.lwjgl.vulkan.VkCommandBuffer
import org.lwjgl.vulkan.VkCommandBufferAllocateInfo
import org.lwjgl.vulkan.VkCommandBufferBeginInfo
import org.lwjgl.vulkan.VkCommandPoolCreateInfo
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkImageMemoryBarrier
import org.lwjgl.vulkan.VkMemoryAllocateInfo
import org.lwjgl.vulkan.VkMemoryRequirements
import org.lwjgl.vulkan.VkPhysicalDevice
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties
import org.lwjgl.vulkan.VkQueue
import org.lwjgl.vulkan.VkSubmitInfo
import java.awt.image.BufferedImage
import java.nio.file.Path
import javax.imageio.ImageIO

/** Reads the prototype's completed offscreen image into a PNG for visual review. */
internal object VulkanPrototypeCapture {
    fun save(
        device: VkDevice,
        physicalDevice: VkPhysicalDevice,
        queue: VkQueue,
        queueFamily: Int,
        image: Long,
        format: Int,
        width: Int,
        height: Int,
        path: Path,
    ) {
        require(VulkanFormats.isCapturable(format)) {
            "PNG capture does not support Vulkan format $format."
        }
        val bytes = Math.multiplyExact(Math.multiplyExact(width, height), 4)
        MemoryStack.stackPush().use { stack ->
            val output = stack.mallocLong(1)
            val bufferInfo =
                VkBufferCreateInfo
                    .calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO)
                    .size(bytes.toLong())
                    .usage(VK10.VK_BUFFER_USAGE_TRANSFER_DST_BIT)
                    .sharingMode(VK10.VK_SHARING_MODE_EXCLUSIVE)
            result(VK10.vkCreateBuffer(device, bufferInfo, null, output), "create capture buffer")
            val buffer = output[0]
            var memory = VK10.VK_NULL_HANDLE
            try {
                val requirements = VkMemoryRequirements.calloc(stack)
                VK10.vkGetBufferMemoryRequirements(device, buffer, requirements)
                val properties = VkPhysicalDeviceMemoryProperties.calloc(stack)
                VK10.vkGetPhysicalDeviceMemoryProperties(physicalDevice, properties)
                val flags = VK10.VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT or VK10.VK_MEMORY_PROPERTY_HOST_COHERENT_BIT
                val memoryType =
                    (0 until properties.memoryTypeCount()).firstOrNull { index ->
                        requirements.memoryTypeBits() and (1 shl index) != 0 &&
                            properties.memoryTypes(index).propertyFlags() and flags == flags
                    } ?: error("No host-coherent Vulkan memory is available for PNG capture.")
                val allocation =
                    VkMemoryAllocateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO)
                        .allocationSize(requirements.size())
                        .memoryTypeIndex(memoryType)
                result(VK10.vkAllocateMemory(device, allocation, null, output), "allocate capture memory")
                memory = output[0]
                result(VK10.vkBindBufferMemory(device, buffer, memory, 0), "bind capture memory")
                val poolInfo =
                    VkCommandPoolCreateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO)
                        .queueFamilyIndex(queueFamily)
                result(VK10.vkCreateCommandPool(device, poolInfo, null, output), "create capture command pool")
                val pool = output[0]
                try {
                    val commandInfo =
                        VkCommandBufferAllocateInfo
                            .calloc(stack)
                            .sType(VK10.VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO)
                            .commandPool(pool)
                            .level(VK10.VK_COMMAND_BUFFER_LEVEL_PRIMARY)
                            .commandBufferCount(1)
                    val pointer = stack.mallocPointer(1)
                    result(VK10.vkAllocateCommandBuffers(device, commandInfo, pointer), "allocate capture command buffer")
                    val commandBuffer = VkCommandBuffer(pointer[0], device)
                    val begin = VkCommandBufferBeginInfo.calloc(stack).sType(VK10.VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO)
                    result(VK10.vkBeginCommandBuffer(commandBuffer, begin), "begin capture commands")
                    val barrier = VkImageMemoryBarrier.calloc(1, stack)
                    barrier[0]
                        .sType(VK10.VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER)
                        .image(image)
                        .oldLayout(VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
                        .newLayout(VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL)
                        .srcQueueFamilyIndex(VK10.VK_QUEUE_FAMILY_IGNORED)
                        .dstQueueFamilyIndex(VK10.VK_QUEUE_FAMILY_IGNORED)
                        .srcAccessMask(VK10.VK_ACCESS_SHADER_READ_BIT)
                        .dstAccessMask(VK10.VK_ACCESS_TRANSFER_READ_BIT)
                    barrier[0]
                        .subresourceRange()
                        .aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT)
                        .baseMipLevel(0)
                        .levelCount(1)
                        .baseArrayLayer(0)
                        .layerCount(1)
                    VK10.vkCmdPipelineBarrier(
                        commandBuffer,
                        VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT,
                        VK10.VK_PIPELINE_STAGE_TRANSFER_BIT,
                        0,
                        null,
                        null,
                        barrier,
                    )
                    val region = VkBufferImageCopy.calloc(1, stack)
                    region[0].bufferOffset(0).bufferRowLength(0).bufferImageHeight(0)
                    region[0]
                        .imageSubresource()
                        .aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT)
                        .mipLevel(0)
                        .baseArrayLayer(0)
                        .layerCount(1)
                    region[0].imageOffset().set(0, 0, 0)
                    region[0].imageExtent().set(width, height, 1)
                    VK10.vkCmdCopyImageToBuffer(commandBuffer, image, VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, buffer, region)
                    barrier[0]
                        .oldLayout(VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL)
                        .newLayout(VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
                        .srcAccessMask(VK10.VK_ACCESS_TRANSFER_READ_BIT)
                        .dstAccessMask(VK10.VK_ACCESS_SHADER_READ_BIT)
                    VK10.vkCmdPipelineBarrier(
                        commandBuffer,
                        VK10.VK_PIPELINE_STAGE_TRANSFER_BIT,
                        VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT,
                        0,
                        null,
                        null,
                        barrier,
                    )
                    result(VK10.vkEndCommandBuffer(commandBuffer), "end capture commands")
                    val submit =
                        VkSubmitInfo
                            .calloc(stack)
                            .sType(VK10.VK_STRUCTURE_TYPE_SUBMIT_INFO)
                            .pCommandBuffers(stack.pointers(commandBuffer.address()))
                    result(VK10.vkQueueSubmit(queue, submit, VK10.VK_NULL_HANDLE), "submit capture")
                    result(VK10.vkQueueWaitIdle(queue), "wait for capture")
                    val mapped = stack.mallocPointer(1)
                    result(VK10.vkMapMemory(device, memory, 0, bytes.toLong(), 0, mapped), "map capture pixels")
                    try {
                        val pixels = MemoryUtil.memByteBuffer(mapped[0], bytes)
                        val rgb = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
                        val bgra = VulkanFormats.isBgra(format)
                        for (y in 0 until height) {
                            for (x in 0 until width) {
                                val offset = (y * width + x) * 4
                                val red = pixels.get(offset + if (bgra) 2 else 0).toInt() and 0xff
                                val green = pixels.get(offset + 1).toInt() and 0xff
                                val blue = pixels.get(offset + if (bgra) 0 else 2).toInt() and 0xff
                                val alpha = pixels.get(offset + 3).toInt() and 0xff
                                rgb.setRGB(x, y, alpha shl 24 or (red shl 16) or (green shl 8) or blue)
                            }
                        }
                        check(ImageIO.write(rgb, "png", path.toFile())) { "No PNG writer is available." }
                    } finally {
                        VK10.vkUnmapMemory(device, memory)
                    }
                } finally {
                    VK10.vkDestroyCommandPool(device, pool, null)
                }
            } finally {
                VK10.vkDestroyBuffer(device, buffer, null)
                if (memory != VK10.VK_NULL_HANDLE) VK10.vkFreeMemory(device, memory, null)
            }
        }
    }

    private fun result(
        code: Int,
        action: String,
    ) {
        check(code == VK10.VK_SUCCESS) { "Could not $action (VkResult $code)." }
    }
}
