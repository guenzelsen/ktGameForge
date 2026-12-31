package io.github.guenzelsen.ktGameForge.graphics.vulkan

import io.github.guenzelsen.ktGameForge.graphics.resource.MipChain
import io.github.guenzelsen.ktGameForge.graphics.resource.MipLevel
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureFilter
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureResource
import org.lwjgl.stb.STBImage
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
import org.lwjgl.vulkan.VkImageCreateInfo
import org.lwjgl.vulkan.VkImageMemoryBarrier
import org.lwjgl.vulkan.VkImageViewCreateInfo
import org.lwjgl.vulkan.VkMemoryAllocateInfo
import org.lwjgl.vulkan.VkMemoryRequirements
import org.lwjgl.vulkan.VkPhysicalDevice
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties
import org.lwjgl.vulkan.VkQueue
import org.lwjgl.vulkan.VkSamplerCreateInfo
import java.nio.ByteBuffer

/** Uploads and owns a Vulkan sampled image, sRGB for colour or UNORM for data such as normal maps. */
internal class VulkanPrototypeTexture(
    private val device: VkDevice,
    private val physicalDevice: VkPhysicalDevice,
    private val queue: VkQueue,
    private val queueFamily: Int,
    private val width: Int = CHECKER_WIDTH,
    private val height: Int = CHECKER_HEIGHT,
    private val sourcePixels: ByteBuffer? = null,
    private val filter: Int = VK10.VK_FILTER_NEAREST,
    /** False stores the bytes unchanged, which normal maps need. */
    private val srgb: Boolean = true,
    /** A full mip chain, starting with the [width]×[height] level; empty uploads [sourcePixels] alone. */
    private val mips: List<MipLevel> = emptyList(),
    /** Builds the other levels from [sourcePixels] on the GPU; see [VulkanMipBlit] for what that requires. */
    private val blitMips: Boolean = false,
) : TextureResource {
    private val imageFormat get() = format(srgb)

    companion object {
        const val CHECKER_WIDTH = 2
        const val CHECKER_HEIGHT = 2
        const val CHANNELS = 4
        private const val OPAQUE_WHITE = 0xff.toByte()

        private fun format(srgb: Boolean) = if (srgb) VK10.VK_FORMAT_R8G8B8A8_SRGB else VK10.VK_FORMAT_R8G8B8A8_UNORM

        /** A 1×1 opaque white image, bound for untextured meshes as OpenGL binds its white texture. */
        fun white(
            device: VkDevice,
            physicalDevice: VkPhysicalDevice,
            queue: VkQueue,
            queueFamily: Int,
        ): VulkanPrototypeTexture {
            val pixels = MemoryUtil.memAlloc(CHANNELS)
            try {
                repeat(CHANNELS) { pixels.put(it, OPAQUE_WHITE) }
                return VulkanPrototypeTexture(device, physicalDevice, queue, queueFamily, 1, 1, pixels)
            } finally {
                MemoryUtil.memFree(pixels)
            }
        }

        /**
         * Decodes an asset texture and uploads it with the engine's scene UV orientation. [usesAlpha] prepares colour
         * for materials that read the alpha.
         */
        fun fromFile(
            device: VkDevice,
            physicalDevice: VkPhysicalDevice,
            queue: VkQueue,
            queueFamily: Int,
            filePath: String,
            srgb: Boolean = true,
            filter: TextureFilter = TextureFilter.PIXELATED,
            usesAlpha: Boolean = false,
        ): VulkanPrototypeTexture =
            MemoryStack.stackPush().use { stack ->
                val width = stack.mallocInt(1)
                val height = stack.mallocInt(1)
                val channels = stack.mallocInt(1)
                STBImage.stbi_set_flip_vertically_on_load(true)
                try {
                    val pixels =
                        STBImage.stbi_load(filePath, width, height, channels, CHANNELS)
                            ?: error("Could not decode texture '$filePath': ${STBImage.stbi_failure_reason()}")
                    try {
                        // Blits average plain values: fine for normal maps, which the shader renormalizes, and for
                        // colour whose alpha is ignored or opaque. Transparency needs the alpha-weighted CPU chain.
                        val blit =
                            VulkanMipBlit.isSupported(physicalDevice, format(srgb)) &&
                                (!srgb || !usesAlpha || VulkanMipBlit.isOpaque(pixels))
                        VulkanPrototypeTexture(
                            device,
                            physicalDevice,
                            queue,
                            queueFamily,
                            width[0],
                            height[0],
                            filter = if (filter == TextureFilter.SMOOTH) VK10.VK_FILTER_LINEAR else VK10.VK_FILTER_NEAREST,
                            srgb = srgb,
                            sourcePixels = pixels.takeIf { blit },
                            mips = if (blit) emptyList() else MipChain.build(pixels, width[0], height[0], srgb, usesAlpha),
                            blitMips = blit,
                        )
                    } finally {
                        STBImage.stbi_image_free(pixels)
                    }
                } finally {
                    STBImage.stbi_set_flip_vertically_on_load(false)
                }
            }
    }

    private val levels = if (blitMips) VulkanMipBlit.levelCount(width, height) else maxOf(mips.size, 1)
    private val pixelBytes =
        if (mips.isEmpty()) {
            Math.multiplyExact(Math.multiplyExact(width, height), CHANNELS)
        } else {
            mips.sumOf { it.pixels.size }
        }

    var image = VK10.VK_NULL_HANDLE
        private set
    private var memory = VK10.VK_NULL_HANDLE
    var imageView = VK10.VK_NULL_HANDLE
        private set
    var sampler = VK10.VK_NULL_HANDLE
        private set
    var beforeClose: (() -> Unit)? = null

    init {
        try {
            require(width > 0 && height > 0) { "Vulkan sampled images must have positive dimensions." }
            MemoryStack.stackPush().use { stack ->
                val staging = createStagingBuffer(stack)
                try {
                    createImage(stack)
                    upload(staging.first, stack)
                    createImageView(stack)
                    createSampler(stack)
                } finally {
                    VK10.vkDestroyBuffer(device, staging.first, null)
                    VK10.vkFreeMemory(device, staging.second, null)
                }
            }
        } catch (error: Throwable) {
            close()
            throw error
        }
    }

    private fun createStagingBuffer(stack: MemoryStack): Pair<Long, Long> {
        val info =
            VkBufferCreateInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO)
                .size(pixelBytes.toLong())
                .usage(VK10.VK_BUFFER_USAGE_TRANSFER_SRC_BIT)
                .sharingMode(VK10.VK_SHARING_MODE_EXCLUSIVE)
        val output = stack.mallocLong(1)
        result(VK10.vkCreateBuffer(device, info, null, output), "create texture staging buffer")
        val buffer = output[0]
        var stagingMemory = VK10.VK_NULL_HANDLE
        try {
            val requirements = VkMemoryRequirements.calloc(stack)
            VK10.vkGetBufferMemoryRequirements(device, buffer, requirements)
            val allocation =
                VkMemoryAllocateInfo
                    .calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO)
                    .allocationSize(requirements.size())
                    .memoryTypeIndex(
                        memoryType(
                            requirements.memoryTypeBits(),
                            VK10.VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT or VK10.VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                            stack,
                        ),
                    )
            result(VK10.vkAllocateMemory(device, allocation, null, output), "allocate texture staging memory")
            stagingMemory = output[0]
            result(VK10.vkBindBufferMemory(device, buffer, stagingMemory, 0), "bind texture staging memory")
            val mapped = stack.mallocPointer(1)
            result(VK10.vkMapMemory(device, stagingMemory, 0, pixelBytes.toLong(), 0, mapped), "map texture staging memory")
            try {
                val pixels = MemoryUtil.memByteBuffer(mapped[0], pixelBytes)
                if (mips.isNotEmpty()) {
                    mips.forEach { pixels.put(it.pixels) }
                } else if (sourcePixels != null) {
                    require(sourcePixels.remaining() == pixelBytes) { "Texture pixel count does not match its dimensions." }
                    pixels.put(sourcePixels.duplicate())
                } else {
                    require(width == CHECKER_WIDTH && height == CHECKER_HEIGHT) { "Custom image dimensions require pixel data." }
                    val colors =
                        intArrayOf(
                            240,
                            188,
                            80,
                            255,
                            40,
                            100,
                            175,
                            255,
                            40,
                            100,
                            175,
                            255,
                            240,
                            188,
                            80,
                            255,
                        )
                    colors.forEach { pixels.put(it.toByte()) }
                }
            } finally {
                VK10.vkUnmapMemory(device, stagingMemory)
            }
            return buffer to stagingMemory
        } catch (error: Throwable) {
            if (stagingMemory != VK10.VK_NULL_HANDLE) VK10.vkFreeMemory(device, stagingMemory, null)
            VK10.vkDestroyBuffer(device, buffer, null)
            throw error
        }
    }

    private fun createImage(stack: MemoryStack) {
        val info =
            VkImageCreateInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO)
                .imageType(VK10.VK_IMAGE_TYPE_2D)
                .format(imageFormat)
                .mipLevels(levels)
                .arrayLayers(1)
                .samples(VK10.VK_SAMPLE_COUNT_1_BIT)
                .tiling(VK10.VK_IMAGE_TILING_OPTIMAL)
                .usage(
                    VK10.VK_IMAGE_USAGE_TRANSFER_DST_BIT or
                        VK10.VK_IMAGE_USAGE_SAMPLED_BIT or
                        // Each blit reads the level above.
                        if (blitMips) VK10.VK_IMAGE_USAGE_TRANSFER_SRC_BIT else 0,
                ).sharingMode(VK10.VK_SHARING_MODE_EXCLUSIVE)
                .initialLayout(VK10.VK_IMAGE_LAYOUT_UNDEFINED)
        info.extent().set(width, height, 1)
        val output = stack.mallocLong(1)
        result(VK10.vkCreateImage(device, info, null, output), "create sampled image")
        image = output[0]
        val requirements = VkMemoryRequirements.calloc(stack)
        VK10.vkGetImageMemoryRequirements(device, image, requirements)
        val allocation =
            VkMemoryAllocateInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO)
                .allocationSize(requirements.size())
                .memoryTypeIndex(memoryType(requirements.memoryTypeBits(), VK10.VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT, stack))
        result(VK10.vkAllocateMemory(device, allocation, null, output), "allocate sampled image memory")
        memory = output[0]
        result(VK10.vkBindImageMemory(device, image, memory, 0), "bind sampled image memory")
    }

    private fun upload(
        stagingBuffer: Long,
        stack: MemoryStack,
    ) {
        val poolInfo =
            VkCommandPoolCreateInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO)
                .queueFamilyIndex(queueFamily)
                .flags(VK10.VK_COMMAND_POOL_CREATE_TRANSIENT_BIT)
        val output = stack.mallocLong(1)
        result(VK10.vkCreateCommandPool(device, poolInfo, null, output), "create texture upload command pool")
        val pool = output[0]
        try {
            val allocation =
                VkCommandBufferAllocateInfo
                    .calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO)
                    .commandPool(pool)
                    .level(VK10.VK_COMMAND_BUFFER_LEVEL_PRIMARY)
                    .commandBufferCount(1)
            val pointer = stack.mallocPointer(1)
            result(VK10.vkAllocateCommandBuffers(device, allocation, pointer), "allocate texture upload command buffer")
            val commandBuffer = VkCommandBuffer(pointer[0], device)
            val begin =
                VkCommandBufferBeginInfo
                    .calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO)
                    .flags(VK10.VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT)
            result(VK10.vkBeginCommandBuffer(commandBuffer, begin), "begin texture upload")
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
                .levelCount(levels)
                .baseArrayLayer(0)
                .layerCount(1)
            VK10.vkCmdPipelineBarrier(
                commandBuffer,
                VK10.VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,
                VK10.VK_PIPELINE_STAGE_TRANSFER_BIT,
                0,
                null,
                null,
                barrier,
            )
            val uploaded = maxOf(mips.size, 1)
            val copy = VkBufferImageCopy.calloc(uploaded, stack)
            var offset = 0L
            for (level in 0 until uploaded) {
                val levelWidth = if (mips.isEmpty()) width else mips[level].width
                val levelHeight = if (mips.isEmpty()) height else mips[level].height
                copy[level].bufferOffset(offset).bufferRowLength(0).bufferImageHeight(0)
                copy[level]
                    .imageSubresource()
                    .aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT)
                    .mipLevel(level)
                    .baseArrayLayer(0)
                    .layerCount(1)
                copy[level].imageOffset().set(0, 0, 0)
                copy[level].imageExtent().set(levelWidth, levelHeight, 1)
                offset += levelWidth.toLong() * levelHeight * CHANNELS
            }
            VK10.vkCmdCopyBufferToImage(commandBuffer, stagingBuffer, image, VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, copy)
            if (blitMips) {
                VulkanMipBlit.record(commandBuffer, image, width, height, levels, stack)
            } else {
                barrier[0]
                    .oldLayout(VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL)
                    .newLayout(VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
                    .srcAccessMask(VK10.VK_ACCESS_TRANSFER_WRITE_BIT)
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
            }
            result(VK10.vkEndCommandBuffer(commandBuffer), "end texture upload")
            val submit =
                org.lwjgl.vulkan.VkSubmitInfo
                    .calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_SUBMIT_INFO)
                    .pCommandBuffers(stack.pointers(commandBuffer.address()))
            result(VK10.vkQueueSubmit(queue, submit, VK10.VK_NULL_HANDLE), "submit texture upload")
            result(VK10.vkQueueWaitIdle(queue), "finish texture upload")
        } finally {
            VK10.vkDestroyCommandPool(device, pool, null)
        }
    }

    private fun createImageView(stack: MemoryStack) {
        val info =
            VkImageViewCreateInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO)
                .image(image)
                .viewType(VK10.VK_IMAGE_VIEW_TYPE_2D)
                .format(imageFormat)
        info
            .subresourceRange()
            .aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT)
            .baseMipLevel(0)
            .levelCount(levels)
            .baseArrayLayer(0)
            .layerCount(1)
        val output = stack.mallocLong(1)
        result(VK10.vkCreateImageView(device, info, null, output), "create sampled image view")
        imageView = output[0]
    }

    private fun createSampler(stack: MemoryStack) {
        val info =
            VkSamplerCreateInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO)
                .magFilter(filter)
                // Distant surfaces blend mip levels; only close-up filtering differs between textures.
                .minFilter(if (levels > 1) VK10.VK_FILTER_LINEAR else filter)
                .mipmapMode(VK10.VK_SAMPLER_MIPMAP_MODE_LINEAR)
                .addressModeU(VK10.VK_SAMPLER_ADDRESS_MODE_REPEAT)
                .addressModeV(VK10.VK_SAMPLER_ADDRESS_MODE_REPEAT)
                .addressModeW(VK10.VK_SAMPLER_ADDRESS_MODE_REPEAT)
                .maxLod((levels - 1).toFloat())
        val output = stack.mallocLong(1)
        result(VK10.vkCreateSampler(device, info, null, output), "create sampled image sampler")
        sampler = output[0]
    }

    private fun memoryType(
        allowed: Int,
        required: Int,
        stack: MemoryStack,
    ): Int {
        val properties = VkPhysicalDeviceMemoryProperties.calloc(stack)
        VK10.vkGetPhysicalDeviceMemoryProperties(physicalDevice, properties)
        for (index in 0 until properties.memoryTypeCount()) {
            if (allowed and (1 shl index) != 0 && properties.memoryTypes(index).propertyFlags() and required == required) return index
        }
        error("Vulkan device has no suitable memory type for flags $required")
    }

    override fun close() {
        beforeClose?.invoke()
        beforeClose = null
        if (image != VK10.VK_NULL_HANDLE) result(VK10.vkDeviceWaitIdle(device), "wait before releasing sampled image")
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
