package io.github.guenzelsen.ktGameForge.graphics.vulkan

import io.github.guenzelsen.ktGameForge.graphics.resource.SkyboxResource
import org.lwjgl.stb.STBImage
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkBufferImageCopy
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkImageCreateInfo
import org.lwjgl.vulkan.VkImageMemoryBarrier
import org.lwjgl.vulkan.VkImageViewCreateInfo
import org.lwjgl.vulkan.VkPhysicalDevice
import org.lwjgl.vulkan.VkQueue
import org.lwjgl.vulkan.VkSamplerCreateInfo

/**
 * Owns the sampled cube image behind a scene skybox.
 *
 * Faces load unflipped in OpenGL order (+X, −X, +Y, −Y, +Z, −Z). The image is `_SRGB`, so sampling decodes the
 * stored bytes and the sRGB scene target encodes them again unchanged, matching OpenGL's raw pass-through.
 */
internal class VulkanSkybox(
    private val device: VkDevice,
    physicalDevice: VkPhysicalDevice,
    queue: VkQueue,
    queueFamily: Int,
    filePaths: List<String>,
) : SkyboxResource {
    companion object {
        const val FACES = 6
        private const val CHANNELS = 4
        private const val FORMAT = VK10.VK_FORMAT_R8G8B8A8_SRGB
    }

    var image = VK10.VK_NULL_HANDLE
        private set
    private var memory = VK10.VK_NULL_HANDLE
    var imageView = VK10.VK_NULL_HANDLE
        private set
    var sampler = VK10.VK_NULL_HANDLE
        private set

    /** Runs before release so descriptor owners can retire references to this image. */
    var beforeClose: (() -> Unit)? = null

    init {
        require(filePaths.size == FACES) { "A skybox needs $FACES face images, got ${filePaths.size}." }
        var staging: VulkanMemory.Buffer? = null
        try {
            val faces = filePaths.map(::decode)
            val size = faces.first().size
            require(faces.all { it.size == size }) { "Skybox faces must all be ${size}x$size pixels." }
            val faceBytes = size.toLong() * size * CHANNELS
            staging =
                VulkanMemory.createBuffer(
                    device,
                    physicalDevice,
                    faceBytes * FACES,
                    VK10.VK_BUFFER_USAGE_TRANSFER_SRC_BIT,
                    VulkanMemory.HOST_COHERENT,
                )
            MemoryStack.stackPush().use { stack ->
                val pointer = stack.mallocPointer(1)
                result(VK10.vkMapMemory(device, staging.memory, 0, staging.size, 0, pointer), "map skybox staging")
                try {
                    val bytes = MemoryUtil.memByteBuffer(pointer[0], staging.size.toInt())
                    faces.forEach { bytes.put(it.pixels) }
                } finally {
                    VK10.vkUnmapMemory(device, staging.memory)
                }
                createImage(physicalDevice, size, stack)
            }
            val buffer = staging.handle
            VulkanCommands.submitOnce(device, queue, queueFamily) { commands, stack ->
                val barrier = VkImageMemoryBarrier.calloc(1, stack)
                barrier[0]
                    .sType(VK10.VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER)
                    .oldLayout(VK10.VK_IMAGE_LAYOUT_UNDEFINED)
                    .newLayout(VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL)
                    .srcQueueFamilyIndex(VK10.VK_QUEUE_FAMILY_IGNORED)
                    .dstQueueFamilyIndex(VK10.VK_QUEUE_FAMILY_IGNORED)
                    .image(image)
                    .srcAccessMask(0)
                    .dstAccessMask(VK10.VK_ACCESS_TRANSFER_WRITE_BIT)
                barrier[0]
                    .subresourceRange()
                    .aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT)
                    .baseMipLevel(0)
                    .levelCount(1)
                    .baseArrayLayer(0)
                    .layerCount(FACES)
                VK10.vkCmdPipelineBarrier(
                    commands,
                    VK10.VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,
                    VK10.VK_PIPELINE_STAGE_TRANSFER_BIT,
                    0,
                    null,
                    null,
                    barrier,
                )
                val copies = VkBufferImageCopy.calloc(FACES, stack)
                for (face in 0 until FACES) {
                    copies[face].bufferOffset(face * faceBytes)
                    copies[face]
                        .imageSubresource()
                        .aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT)
                        .mipLevel(0)
                        .baseArrayLayer(face)
                        .layerCount(1)
                    copies[face].imageExtent().set(size, size, 1)
                }
                VK10.vkCmdCopyBufferToImage(commands, buffer, image, VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, copies)
                barrier[0]
                    .oldLayout(VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL)
                    .newLayout(VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
                    .srcAccessMask(VK10.VK_ACCESS_TRANSFER_WRITE_BIT)
                    .dstAccessMask(VK10.VK_ACCESS_SHADER_READ_BIT)
                VK10.vkCmdPipelineBarrier(
                    commands,
                    VK10.VK_PIPELINE_STAGE_TRANSFER_BIT,
                    VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT,
                    0,
                    null,
                    null,
                    barrier,
                )
            }
            MemoryStack.stackPush().use { stack -> createViewAndSampler(stack) }
        } catch (error: Throwable) {
            close()
            throw error
        } finally {
            staging?.close()
        }
    }

    private class Face(
        val size: Int,
        val pixels: ByteArray,
    )

    private fun decode(path: String): Face =
        MemoryStack.stackPush().use { stack ->
            val width = stack.mallocInt(1)
            val height = stack.mallocInt(1)
            val channels = stack.mallocInt(1)
            STBImage.stbi_set_flip_vertically_on_load(false)
            val pixels =
                STBImage.stbi_load(path, width, height, channels, CHANNELS)
                    ?: error("Failed to load cubemap image '$path': ${STBImage.stbi_failure_reason()}")
            try {
                require(width[0] == height[0] && width[0] > 0) { "Cubemap face '$path' must be square." }
                // Absolute read: stbi_image_free uses the buffer position, which must stay at the allocation start.
                Face(width[0], ByteArray(pixels.remaining()).also { pixels.get(0, it) })
            } finally {
                STBImage.stbi_image_free(pixels)
            }
        }

    private fun createImage(
        physicalDevice: VkPhysicalDevice,
        size: Int,
        stack: MemoryStack,
    ) {
        val info =
            VkImageCreateInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO)
                .flags(VK10.VK_IMAGE_CREATE_CUBE_COMPATIBLE_BIT)
                .imageType(VK10.VK_IMAGE_TYPE_2D)
                .format(FORMAT)
                .mipLevels(1)
                .arrayLayers(FACES)
                .samples(VK10.VK_SAMPLE_COUNT_1_BIT)
                .tiling(VK10.VK_IMAGE_TILING_OPTIMAL)
                .usage(VK10.VK_IMAGE_USAGE_TRANSFER_DST_BIT or VK10.VK_IMAGE_USAGE_SAMPLED_BIT)
                .sharingMode(VK10.VK_SHARING_MODE_EXCLUSIVE)
                .initialLayout(VK10.VK_IMAGE_LAYOUT_UNDEFINED)
        info.extent().set(size, size, 1)
        val output = stack.mallocLong(1)
        result(VK10.vkCreateImage(device, info, null, output), "create skybox image")
        image = output[0]
        memory = VulkanMemory.bindImage(device, physicalDevice, image, VK10.VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT, stack)
    }

    private fun createViewAndSampler(stack: MemoryStack) {
        val viewInfo =
            VkImageViewCreateInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO)
                .image(image)
                .viewType(VK10.VK_IMAGE_VIEW_TYPE_CUBE)
                .format(FORMAT)
        viewInfo
            .subresourceRange()
            .aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT)
            .baseMipLevel(0)
            .levelCount(1)
            .baseArrayLayer(0)
            .layerCount(FACES)
        val output = stack.mallocLong(1)
        result(VK10.vkCreateImageView(device, viewInfo, null, output), "create skybox view")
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
        result(VK10.vkCreateSampler(device, samplerInfo, null, output), "create skybox sampler")
        sampler = output[0]
    }

    override fun close() {
        beforeClose?.invoke()
        beforeClose = null
        if (sampler != VK10.VK_NULL_HANDLE) VK10.vkDestroySampler(device, sampler, null)
        if (imageView != VK10.VK_NULL_HANDLE) VK10.vkDestroyImageView(device, imageView, null)
        if (image != VK10.VK_NULL_HANDLE) VK10.vkDestroyImage(device, image, null)
        if (memory != VK10.VK_NULL_HANDLE) VK10.vkFreeMemory(device, memory, null)
        sampler = VK10.VK_NULL_HANDLE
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
