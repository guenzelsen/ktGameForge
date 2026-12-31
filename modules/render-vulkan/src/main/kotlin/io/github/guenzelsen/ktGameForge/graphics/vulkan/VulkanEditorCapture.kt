package io.github.guenzelsen.ktGameForge.graphics.vulkan

import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkBufferCreateInfo
import org.lwjgl.vulkan.VkBufferImageCopy
import org.lwjgl.vulkan.VkCommandBuffer
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkImageMemoryBarrier
import org.lwjgl.vulkan.VkMemoryAllocateInfo
import org.lwjgl.vulkan.VkMemoryRequirements
import org.lwjgl.vulkan.VkPhysicalDevice
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties
import java.awt.image.BufferedImage
import java.nio.file.Path
import javax.imageio.ImageIO

/** Copies one presented editor image into host memory for a full ImGui screenshot. */
internal class VulkanEditorCapture(
    private val device: VkDevice,
    physicalDevice: VkPhysicalDevice,
    private val format: Int,
    private val width: Int,
    private val height: Int,
) : AutoCloseable {
    private val bytes = Math.multiplyExact(Math.multiplyExact(width, height), 4)
    private var buffer = VK10.VK_NULL_HANDLE
    private var memory = VK10.VK_NULL_HANDLE
    var recorded = false
        private set

    init {
        require(VulkanFormats.isCapturable(format)) {
            "Full editor capture requires an eight-bit RGBA or BGRA swapchain format."
        }
        try {
            MemoryStack.stackPush().use { stack ->
                val output = stack.mallocLong(1)
                val info =
                    VkBufferCreateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO)
                        .size(bytes.toLong())
                        .usage(VK10.VK_BUFFER_USAGE_TRANSFER_DST_BIT)
                        .sharingMode(VK10.VK_SHARING_MODE_EXCLUSIVE)
                result(VK10.vkCreateBuffer(device, info, null, output), "create editor capture buffer")
                buffer = output[0]
                val requirements = VkMemoryRequirements.calloc(stack)
                VK10.vkGetBufferMemoryRequirements(device, buffer, requirements)
                val properties = VkPhysicalDeviceMemoryProperties.calloc(stack)
                VK10.vkGetPhysicalDeviceMemoryProperties(physicalDevice, properties)
                val flags = VK10.VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT or VK10.VK_MEMORY_PROPERTY_HOST_COHERENT_BIT
                val type =
                    (0 until properties.memoryTypeCount()).firstOrNull { index ->
                        requirements.memoryTypeBits() and (1 shl index) != 0 &&
                            properties.memoryTypes(index).propertyFlags() and flags == flags
                    } ?: error("Vulkan GPU has no host-visible coherent memory for editor capture.")
                val allocation =
                    VkMemoryAllocateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO)
                        .allocationSize(requirements.size())
                        .memoryTypeIndex(type)
                result(VK10.vkAllocateMemory(device, allocation, null, output), "allocate editor capture memory")
                memory = output[0]
                result(VK10.vkBindBufferMemory(device, buffer, memory, 0), "bind editor capture memory")
            }
        } catch (error: Throwable) {
            close()
            throw error
        }
    }

    /** Adds a transfer between the GUI render pass and swapchain presentation. */
    fun record(
        commands: VkCommandBuffer,
        image: Long,
        stack: MemoryStack,
    ) {
        val barrier = VkImageMemoryBarrier.calloc(1, stack)
        barrier[0]
            .sType(VK10.VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER)
            .image(image)
            .oldLayout(org.lwjgl.vulkan.KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR)
            .newLayout(VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL)
            .srcQueueFamilyIndex(VK10.VK_QUEUE_FAMILY_IGNORED)
            .dstQueueFamilyIndex(VK10.VK_QUEUE_FAMILY_IGNORED)
            .srcAccessMask(VK10.VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT)
            .dstAccessMask(VK10.VK_ACCESS_TRANSFER_READ_BIT)
        barrier[0]
            .subresourceRange()
            .aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT)
            .baseMipLevel(0)
            .levelCount(1)
            .baseArrayLayer(0)
            .layerCount(1)
        VK10.vkCmdPipelineBarrier(
            commands,
            VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT,
            VK10.VK_PIPELINE_STAGE_TRANSFER_BIT,
            0,
            null,
            null,
            barrier,
        )
        val copy = VkBufferImageCopy.calloc(1, stack)
        copy[0].bufferOffset(0).bufferRowLength(0).bufferImageHeight(0)
        copy[0]
            .imageSubresource()
            .aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT)
            .mipLevel(0)
            .baseArrayLayer(0)
            .layerCount(1)
        copy[0].imageOffset().set(0, 0, 0)
        copy[0].imageExtent().set(width, height, 1)
        VK10.vkCmdCopyImageToBuffer(commands, image, VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, buffer, copy)
        barrier[0]
            .oldLayout(VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL)
            .newLayout(org.lwjgl.vulkan.KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR)
            .srcAccessMask(VK10.VK_ACCESS_TRANSFER_READ_BIT)
            .dstAccessMask(0)
        VK10.vkCmdPipelineBarrier(
            commands,
            VK10.VK_PIPELINE_STAGE_TRANSFER_BIT,
            VK10.VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT,
            0,
            null,
            null,
            barrier,
        )
        recorded = true
    }

    /** Writes the completed transfer after frame submission and queue idle. */
    fun save(path: Path) =
        MemoryStack.stackPush().use { stack ->
            check(recorded) { "No editor frame was captured." }
            val mapped = stack.mallocPointer(1)
            result(VK10.vkMapMemory(device, memory, 0, bytes.toLong(), 0, mapped), "map editor capture")
            try {
                val pixels = MemoryUtil.memByteBuffer(mapped[0], bytes)
                val png = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
                val bgra = VulkanFormats.isBgra(format)
                for (y in 0 until height) {
                    for (x in 0 until width) {
                        val offset = (y * width + x) * 4
                        val red = pixels.get(offset + if (bgra) 2 else 0).toInt() and 0xff
                        val green = pixels.get(offset + 1).toInt() and 0xff
                        val blue = pixels.get(offset + if (bgra) 0 else 2).toInt() and 0xff
                        val alpha = pixels.get(offset + 3).toInt() and 0xff
                        png.setRGB(x, y, alpha shl 24 or (red shl 16) or (green shl 8) or blue)
                    }
                }
                check(ImageIO.write(png, "png", path.toFile())) { "No PNG writer is available." }
            } finally {
                VK10.vkUnmapMemory(device, memory)
            }
        }

    override fun close() {
        if (buffer != VK10.VK_NULL_HANDLE) VK10.vkDestroyBuffer(device, buffer, null)
        if (memory != VK10.VK_NULL_HANDLE) VK10.vkFreeMemory(device, memory, null)
        buffer = VK10.VK_NULL_HANDLE
        memory = VK10.VK_NULL_HANDLE
    }

    private fun result(
        code: Int,
        action: String,
    ) {
        check(code == VK10.VK_SUCCESS) { "Could not $action (VkResult $code)." }
    }
}
