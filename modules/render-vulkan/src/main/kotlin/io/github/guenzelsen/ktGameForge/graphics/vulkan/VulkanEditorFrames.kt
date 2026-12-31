package io.github.guenzelsen.ktGameForge.graphics.vulkan

import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.KHRSwapchain
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkCommandBuffer
import org.lwjgl.vulkan.VkCommandBufferAllocateInfo
import org.lwjgl.vulkan.VkCommandBufferBeginInfo
import org.lwjgl.vulkan.VkCommandPoolCreateInfo
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkFenceCreateInfo
import org.lwjgl.vulkan.VkImageMemoryBarrier
import org.lwjgl.vulkan.VkPresentInfoKHR
import org.lwjgl.vulkan.VkQueue
import org.lwjgl.vulkan.VkSemaphoreCreateInfo
import org.lwjgl.vulkan.VkSubmitInfo

/**
 * Records and presents editor frames with [FRAMES_IN_FLIGHT] frames overlapping CPU and GPU work.
 *
 * Each frame slot owns a command buffer, fence, and acquire semaphore; render-finished semaphores belong to
 * swapchain images. Frame serials start at 1 and identify submitted frames for deferred resource release.
 */
internal class VulkanEditorFrames(
    private val device: VkDevice,
    private val queue: VkQueue,
    queueFamily: Int,
    private var swapchain: Long,
) : AutoCloseable {
    companion object {
        /** Frames the CPU may record ahead of the GPU. */
        const val FRAMES_IN_FLIGHT = 2
    }

    /** Presentation state reported by the acquire and present calls. */
    enum class Outcome { CURRENT, SUBOPTIMAL, OUT_OF_DATE }

    private var pool = VK10.VK_NULL_HANDLE
    private val commandBuffers = arrayOfNulls<VkCommandBuffer>(FRAMES_IN_FLIGHT)
    private val fences = LongArray(FRAMES_IN_FLIGHT)
    private val acquireSemaphores = LongArray(FRAMES_IN_FLIGHT)
    private val slotSerials = LongArray(FRAMES_IN_FLIGHT)
    private var renderSemaphores = LongArray(0)

    /** Serial of the most recently submitted frame; 0 before the first submission. */
    var submittedSerial = 0L
        private set

    /** Serial the next submitted frame will receive; resources used while building a frame retire at it. */
    val recordingSerial: Long get() = submittedSerial + 1

    /** Frame slot the next [present] records into; per-frame host buffers are indexed by it. */
    val currentSlot: Int get() = (submittedSerial % FRAMES_IN_FLIGHT).toInt()

    init {
        try {
            MemoryStack.stackPush().use { stack ->
                val poolInfo =
                    VkCommandPoolCreateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO)
                        .queueFamilyIndex(queueFamily)
                        .flags(VK10.VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT)
                val output = stack.mallocLong(1)
                result(VK10.vkCreateCommandPool(device, poolInfo, null, output), "create editor command pool")
                pool = output[0]
                val allocation =
                    VkCommandBufferAllocateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO)
                        .commandPool(pool)
                        .level(VK10.VK_COMMAND_BUFFER_LEVEL_PRIMARY)
                        .commandBufferCount(FRAMES_IN_FLIGHT)
                val pointers = stack.mallocPointer(FRAMES_IN_FLIGHT)
                result(VK10.vkAllocateCommandBuffers(device, allocation, pointers), "allocate editor command buffers")
                for (slot in 0 until FRAMES_IN_FLIGHT) commandBuffers[slot] = VkCommandBuffer(pointers[slot], device)
                val semaphoreInfo = VkSemaphoreCreateInfo.calloc(stack).sType(VK10.VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO)
                val fenceInfo =
                    VkFenceCreateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_FENCE_CREATE_INFO)
                        .flags(VK10.VK_FENCE_CREATE_SIGNALED_BIT)
                for (slot in 0 until FRAMES_IN_FLIGHT) {
                    result(VK10.vkCreateSemaphore(device, semaphoreInfo, null, output), "create editor acquire semaphore")
                    acquireSemaphores[slot] = output[0]
                    result(VK10.vkCreateFence(device, fenceInfo, null, output), "create editor frame fence")
                    fences[slot] = output[0]
                }
            }
            createRenderSemaphores()
        } catch (error: Throwable) {
            close()
            throw error
        }
    }

    /** Switches to a recreated swapchain; the caller must have waited for the device to idle. */
    fun replaceSwapchain(replacement: Long) {
        destroyRenderSemaphores()
        swapchain = replacement
        createRenderSemaphores()
    }

    /** Highest frame serial known to be complete on the GPU, without blocking. */
    fun completedSerial(): Long {
        var completed = submittedSerial
        for (slot in 0 until FRAMES_IN_FLIGHT) {
            if (slotSerials[slot] == 0L) continue
            if (VK10.vkGetFenceStatus(device, fences[slot]) == VK10.VK_NOT_READY) {
                completed = minOf(completed, slotSerials[slot] - 1)
            }
        }
        return completed
    }

    /**
     * Waits for the current slot, acquires an image, records it with [record], submits, and presents.
     *
     * If [record] throws after acquisition, the image is still submitted and presented with a layout-only
     * command buffer so the acquire semaphore and image return to a valid state before the error propagates.
     */
    fun present(
        beforeRecord: () -> Unit = {},
        record: (VkCommandBuffer, Int, MemoryStack) -> Unit,
    ): Outcome =
        MemoryStack.stackPush().use { stack ->
            val slot = currentSlot
            result(VK10.vkWaitForFences(device, fences[slot], true, Long.MAX_VALUE), "wait for editor frame")
            beforeRecord()
            val index = stack.mallocInt(1)
            val acquired =
                KHRSwapchain.vkAcquireNextImageKHR(
                    device,
                    swapchain,
                    Long.MAX_VALUE,
                    acquireSemaphores[slot],
                    VK10.VK_NULL_HANDLE,
                    index,
                )
            if (acquired == KHRSwapchain.VK_ERROR_OUT_OF_DATE_KHR) return@use Outcome.OUT_OF_DATE
            check(acquired == VK10.VK_SUCCESS || acquired == KHRSwapchain.VK_SUBOPTIMAL_KHR) {
                "Could not acquire editor swapchain image (VkResult $acquired)."
            }
            val commands = checkNotNull(commandBuffers[slot])
            result(VK10.vkResetCommandBuffer(commands, 0), "reset editor command buffer")
            val failure = runCatching { record(commands, index[0], stack) }.exceptionOrNull()
            if (failure != null) {
                result(VK10.vkResetCommandBuffer(commands, 0), "reset failed editor command buffer")
                recordPresentTransition(commands, index[0], stack)
            }
            val presented =
                try {
                    submitAndPresent(slot, commands, index[0], stack)
                } catch (error: Throwable) {
                    failure?.addSuppressed(error)
                    throw failure ?: error
                }
            if (failure != null) throw failure
            when {
                presented == KHRSwapchain.VK_ERROR_OUT_OF_DATE_KHR -> Outcome.OUT_OF_DATE
                presented == KHRSwapchain.VK_SUBOPTIMAL_KHR || acquired == KHRSwapchain.VK_SUBOPTIMAL_KHR -> Outcome.SUBOPTIMAL
                else -> Outcome.CURRENT
            }
        }

    private fun submitAndPresent(
        slot: Int,
        commands: VkCommandBuffer,
        imageIndex: Int,
        stack: MemoryStack,
    ): Int {
        result(VK10.vkResetFences(device, fences[slot]), "reset editor frame fence")
        val submit =
            VkSubmitInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_SUBMIT_INFO)
                .waitSemaphoreCount(1)
                .pWaitSemaphores(stack.longs(acquireSemaphores[slot]))
                .pWaitDstStageMask(stack.ints(VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT))
                .pCommandBuffers(stack.pointers(commands.address()))
                .pSignalSemaphores(stack.longs(renderSemaphores[imageIndex]))
        result(VK10.vkQueueSubmit(queue, submit, fences[slot]), "submit editor frame")
        submittedSerial++
        slotSerials[slot] = submittedSerial
        val present =
            VkPresentInfoKHR
                .calloc(stack)
                .sType(KHRSwapchain.VK_STRUCTURE_TYPE_PRESENT_INFO_KHR)
                .pWaitSemaphores(stack.longs(renderSemaphores[imageIndex]))
                .swapchainCount(1)
                .pSwapchains(stack.longs(swapchain))
                .pImageIndices(stack.ints(imageIndex))
        val code = KHRSwapchain.vkQueuePresentKHR(queue, present)
        check(code == VK10.VK_SUCCESS || code == KHRSwapchain.VK_SUBOPTIMAL_KHR || code == KHRSwapchain.VK_ERROR_OUT_OF_DATE_KHR) {
            "Could not present editor swapchain image (VkResult $code)."
        }
        return code
    }

    /** Moves an acquired image to the present layout without drawing, used only after a recording failure. */
    private fun recordPresentTransition(
        commands: VkCommandBuffer,
        imageIndex: Int,
        stack: MemoryStack,
    ) {
        val images = stack.mallocLong(renderSemaphores.size)
        val count = stack.ints(renderSemaphores.size)
        result(KHRSwapchain.vkGetSwapchainImagesKHR(device, swapchain, count, images), "get editor swapchain images")
        val begin = VkCommandBufferBeginInfo.calloc(stack).sType(VK10.VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO)
        result(VK10.vkBeginCommandBuffer(commands, begin), "begin recovery command buffer")
        val barrier = VkImageMemoryBarrier.calloc(1, stack)
        barrier[0]
            .sType(VK10.VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER)
            .oldLayout(VK10.VK_IMAGE_LAYOUT_UNDEFINED)
            .newLayout(KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR)
            .srcQueueFamilyIndex(VK10.VK_QUEUE_FAMILY_IGNORED)
            .dstQueueFamilyIndex(VK10.VK_QUEUE_FAMILY_IGNORED)
            .image(images[imageIndex])
            .srcAccessMask(0)
            .dstAccessMask(0)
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
            VK10.VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT,
            0,
            null,
            null,
            barrier,
        )
        result(VK10.vkEndCommandBuffer(commands), "end recovery command buffer")
    }

    private fun createRenderSemaphores() =
        MemoryStack.stackPush().use { stack ->
            val count = stack.mallocInt(1)
            result(KHRSwapchain.vkGetSwapchainImagesKHR(device, swapchain, count, null), "count editor swapchain images")
            renderSemaphores = LongArray(count[0])
            val semaphoreInfo = VkSemaphoreCreateInfo.calloc(stack).sType(VK10.VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO)
            val output = stack.mallocLong(1)
            for (index in renderSemaphores.indices) {
                result(VK10.vkCreateSemaphore(device, semaphoreInfo, null, output), "create editor render semaphore")
                renderSemaphores[index] = output[0]
            }
        }

    private fun destroyRenderSemaphores() {
        for (semaphore in renderSemaphores) if (semaphore != VK10.VK_NULL_HANDLE) VK10.vkDestroySemaphore(device, semaphore, null)
        renderSemaphores = LongArray(0)
    }

    override fun close() {
        VK10.vkDeviceWaitIdle(device)
        destroyRenderSemaphores()
        for (slot in 0 until FRAMES_IN_FLIGHT) {
            if (fences[slot] != VK10.VK_NULL_HANDLE) VK10.vkDestroyFence(device, fences[slot], null)
            if (acquireSemaphores[slot] != VK10.VK_NULL_HANDLE) VK10.vkDestroySemaphore(device, acquireSemaphores[slot], null)
            fences[slot] = VK10.VK_NULL_HANDLE
            acquireSemaphores[slot] = VK10.VK_NULL_HANDLE
        }
        if (pool != VK10.VK_NULL_HANDLE) VK10.vkDestroyCommandPool(device, pool, null)
        pool = VK10.VK_NULL_HANDLE
    }

    private fun result(
        code: Int,
        operation: String,
    ) {
        check(code == VK10.VK_SUCCESS) { "Could not $operation (VkResult $code)." }
    }
}
