package io.github.guenzelsen.ktGameForge.graphics.vulkan

import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkCommandBuffer
import org.lwjgl.vulkan.VkFormatProperties
import org.lwjgl.vulkan.VkImageBlit
import org.lwjgl.vulkan.VkImageMemoryBarrier
import org.lwjgl.vulkan.VkPhysicalDevice
import java.nio.ByteBuffer

/** Builds mip levels on the GPU by blitting each level from the one above it. */
internal object VulkanMipBlit {
    private const val REQUIRED_FEATURES =
        VK10.VK_FORMAT_FEATURE_BLIT_SRC_BIT or
            VK10.VK_FORMAT_FEATURE_BLIT_DST_BIT or
            VK10.VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT
    private const val ALPHA_OFFSET = 3
    private const val OPAQUE = 0xff.toByte()

    /** Number of levels from [width]×[height] down to 1×1. */
    fun levelCount(
        width: Int,
        height: Int,
    ): Int = Int.SIZE_BITS - Integer.numberOfLeadingZeros(maxOf(width, height))

    /**
     * Whether every texel of the RGBA [pixels] is fully opaque. A blit cannot weight colour by alpha, so images with
     * transparency would get dark fringes.
     */
    fun isOpaque(pixels: ByteBuffer): Boolean = (pixels.position() + ALPHA_OFFSET until pixels.limit() step VulkanPrototypeTexture.CHANNELS).all { pixels.get(it) == OPAQUE }

    /** Whether images of [format] can be blitted with linear filtering. */
    fun isSupported(
        physicalDevice: VkPhysicalDevice,
        format: Int,
    ): Boolean =
        MemoryStack.stackPush().use { stack ->
            val properties = VkFormatProperties.calloc(stack)
            VK10.vkGetPhysicalDeviceFormatProperties(physicalDevice, format, properties)
            properties.optimalTilingFeatures() and REQUIRED_FEATURES == REQUIRED_FEATURES
        }

    /**
     * Fills levels 1 until [levels] of [image] from level 0 and leaves all levels readable by fragment shaders. Every
     * level must be in the transfer destination layout, with level 0 written by a transfer. sRGB formats are
     * averaged in linear light.
     */
    fun record(
        commandBuffer: VkCommandBuffer,
        image: Long,
        width: Int,
        height: Int,
        levels: Int,
        stack: MemoryStack,
    ) {
        val barrier = VkImageMemoryBarrier.calloc(1, stack)
        barrier[0]
            .sType(VK10.VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER)
            .srcQueueFamilyIndex(VK10.VK_QUEUE_FAMILY_IGNORED)
            .dstQueueFamilyIndex(VK10.VK_QUEUE_FAMILY_IGNORED)
            .image(image)
        barrier[0]
            .subresourceRange()
            .aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT)
            .levelCount(1)
            .baseArrayLayer(0)
            .layerCount(1)
        val blit = VkImageBlit.calloc(1, stack)
        for (level in 1 until levels) {
            transition(
                commandBuffer,
                barrier,
                level - 1,
                VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                VK10.VK_ACCESS_TRANSFER_WRITE_BIT,
                VK10.VK_ACCESS_TRANSFER_READ_BIT,
                VK10.VK_PIPELINE_STAGE_TRANSFER_BIT,
            )
            blit[0]
                .srcSubresource()
                .aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT)
                .mipLevel(level - 1)
                .layerCount(1)
            blit[0]
                .dstSubresource()
                .aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT)
                .mipLevel(level)
                .layerCount(1)
            blit[0].srcOffsets(1).set(maxOf(width shr (level - 1), 1), maxOf(height shr (level - 1), 1), 1)
            blit[0].dstOffsets(1).set(maxOf(width shr level, 1), maxOf(height shr level, 1), 1)
            VK10.vkCmdBlitImage(
                commandBuffer,
                image,
                VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                image,
                VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                blit,
                VK10.VK_FILTER_LINEAR,
            )
            transition(
                commandBuffer,
                barrier,
                level - 1,
                VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
                VK10.VK_ACCESS_TRANSFER_READ_BIT,
                VK10.VK_ACCESS_SHADER_READ_BIT,
                VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT,
            )
        }
        // The last level is only ever a destination.
        transition(
            commandBuffer,
            barrier,
            levels - 1,
            VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
            VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
            VK10.VK_ACCESS_TRANSFER_WRITE_BIT,
            VK10.VK_ACCESS_SHADER_READ_BIT,
            VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT,
        )
    }

    private fun transition(
        commandBuffer: VkCommandBuffer,
        barrier: VkImageMemoryBarrier.Buffer,
        level: Int,
        oldLayout: Int,
        newLayout: Int,
        sourceAccess: Int,
        targetAccess: Int,
        targetStage: Int,
    ) {
        barrier[0]
            .oldLayout(oldLayout)
            .newLayout(newLayout)
            .srcAccessMask(sourceAccess)
            .dstAccessMask(targetAccess)
        barrier[0].subresourceRange().baseMipLevel(level)
        VK10.vkCmdPipelineBarrier(commandBuffer, VK10.VK_PIPELINE_STAGE_TRANSFER_BIT, targetStage, 0, null, null, barrier)
    }
}
