package io.github.guenzelsen.ktGameForge.graphics.vulkan

import org.lwjgl.glfw.GLFW
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.KHRSwapchain
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkClearColorValue
import org.lwjgl.vulkan.VkCommandBuffer
import org.lwjgl.vulkan.VkCommandBufferAllocateInfo
import org.lwjgl.vulkan.VkCommandBufferBeginInfo
import org.lwjgl.vulkan.VkCommandPoolCreateInfo
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkFenceCreateInfo
import org.lwjgl.vulkan.VkImageMemoryBarrier
import org.lwjgl.vulkan.VkImageSubresourceRange
import org.lwjgl.vulkan.VkPresentInfoKHR
import org.lwjgl.vulkan.VkQueue
import org.lwjgl.vulkan.VkSemaphoreCreateInfo
import org.lwjgl.vulkan.VkSubmitInfo

/** Submits a bounded frame sequence to a Vulkan swapchain. */
internal object VulkanClearFrames {
    private const val FRAME_COUNT = 60
    private const val ACQUIRE_TIMEOUT_NANOS = 1_000_000L
    private const val ACQUIRE_RETRY_LIMIT_NANOS = 5_000_000_000L

    /** Displays clear-color frames while exercising acquire, submit, and present. */
    fun run(
        window: Long,
        device: VkDevice,
        queue: VkQueue,
        queueFamily: Int,
        swapchain: Long,
        frameLimit: Int = FRAME_COUNT,
        waitForEvents: Boolean = true,
        recorder: ((VkCommandBuffer, Int, MemoryStack) -> Unit)? = null,
    ): Int {
        MemoryStack.stackPush().use { stack ->
            val count = stack.mallocInt(1)
            result(KHRSwapchain.vkGetSwapchainImagesKHR(device, swapchain, count, null), "count swapchain images")
            val images = stack.mallocLong(count[0])
            result(KHRSwapchain.vkGetSwapchainImagesKHR(device, swapchain, count, images), "get swapchain images")
            val initialized = BooleanArray(count[0])

            val poolInfo =
                VkCommandPoolCreateInfo
                    .calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO)
                    .queueFamilyIndex(queueFamily)
                    .flags(VK10.VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT)
            val poolPointer = stack.mallocLong(1)
            result(VK10.vkCreateCommandPool(device, poolInfo, null, poolPointer), "create command pool")
            val pool = poolPointer[0]
            try {
                val allocation =
                    VkCommandBufferAllocateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO)
                        .commandPool(pool)
                        .level(VK10.VK_COMMAND_BUFFER_LEVEL_PRIMARY)
                        .commandBufferCount(1)
                val bufferPointer = stack.mallocPointer(1)
                result(VK10.vkAllocateCommandBuffers(device, allocation, bufferPointer), "allocate command buffer")
                val commandBuffer = VkCommandBuffer(bufferPointer[0], device)
                val semaphoreInfo = VkSemaphoreCreateInfo.calloc(stack).sType(VK10.VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO)
                val semaphorePointer = stack.mallocLong(1)
                result(VK10.vkCreateSemaphore(device, semaphoreInfo, null, semaphorePointer), "create acquire semaphore")
                val imageAvailable = semaphorePointer[0]
                try {
                    val renderComplete = LongArray(count[0])
                    var renderSemaphoresCreated = 0
                    try {
                        for (index in renderComplete.indices) {
                            result(VK10.vkCreateSemaphore(device, semaphoreInfo, null, semaphorePointer), "create render semaphore")
                            renderComplete[index] = semaphorePointer[0]
                            renderSemaphoresCreated++
                        }
                        val fenceInfo =
                            VkFenceCreateInfo
                                .calloc(stack)
                                .sType(VK10.VK_STRUCTURE_TYPE_FENCE_CREATE_INFO)
                                .flags(VK10.VK_FENCE_CREATE_SIGNALED_BIT)
                        val fencePointer = stack.mallocLong(1)
                        result(VK10.vkCreateFence(device, fenceInfo, null, fencePointer), "create frame fence")
                        val fence = fencePointer[0]
                        try {
                            GLFW.glfwShowWindow(window)
                            var frames = 0
                            while (frames < frameLimit && !GLFW.glfwWindowShouldClose(window)) {
                                if (!waitForFramebuffer(window)) return frames
                                if (waitForEvents) GLFW.glfwWaitEventsTimeout(0.02)
                                result(VK10.vkWaitForFences(device, fence, true, Long.MAX_VALUE), "wait for frame fence")
                                MemoryStack.stackPush().use { frameStack ->
                                    val imageIndex = frameStack.mallocInt(1)
                                    val acquire = acquireImage(window, device, swapchain, imageAvailable, imageIndex)
                                    if (acquire == KHRSwapchain.VK_ERROR_OUT_OF_DATE_KHR) return frames
                                    check(acquire == VK10.VK_SUCCESS || acquire == KHRSwapchain.VK_SUBOPTIMAL_KHR) {
                                        "Could not acquire swapchain image on frame $frames (VkResult $acquire)."
                                    }
                                    result(VK10.vkResetFences(device, fence), "reset frame fence")
                                    result(VK10.vkResetCommandBuffer(commandBuffer, 0), "reset command buffer")
                                    if (recorder ==
                                        null
                                    ) {
                                        recordClear(commandBuffer, images[imageIndex[0]], initialized[imageIndex[0]], frameStack)
                                    } else {
                                        recorder(commandBuffer, imageIndex[0], frameStack)
                                    }
                                    initialized[imageIndex[0]] = true
                                    val presentSemaphore = renderComplete[imageIndex[0]]
                                    val submit =
                                        VkSubmitInfo
                                            .calloc(frameStack)
                                            .sType(VK10.VK_STRUCTURE_TYPE_SUBMIT_INFO)
                                            .waitSemaphoreCount(1)
                                            .pWaitSemaphores(frameStack.longs(imageAvailable))
                                            .pWaitDstStageMask(
                                                frameStack.ints(
                                                    if (recorder ==
                                                        null
                                                    ) {
                                                        VK10.VK_PIPELINE_STAGE_TRANSFER_BIT
                                                    } else {
                                                        VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT
                                                    },
                                                ),
                                            ).pCommandBuffers(frameStack.pointers(commandBuffer.address()))
                                            .pSignalSemaphores(frameStack.longs(presentSemaphore))
                                    result(VK10.vkQueueSubmit(queue, submit, fence), "submit clear frame")
                                    val present =
                                        VkPresentInfoKHR
                                            .calloc(frameStack)
                                            .sType(KHRSwapchain.VK_STRUCTURE_TYPE_PRESENT_INFO_KHR)
                                            .pWaitSemaphores(frameStack.longs(presentSemaphore))
                                            .swapchainCount(1)
                                            .pSwapchains(frameStack.longs(swapchain))
                                            .pImageIndices(frameStack.ints(imageIndex[0]))
                                    val presentResult = KHRSwapchain.vkQueuePresentKHR(queue, present)
                                    check(
                                        presentResult == VK10.VK_SUCCESS ||
                                            presentResult == KHRSwapchain.VK_SUBOPTIMAL_KHR ||
                                            presentResult == KHRSwapchain.VK_ERROR_OUT_OF_DATE_KHR,
                                    ) {
                                        "Could not present swapchain image (VkResult $presentResult)."
                                    }
                                    result(VK10.vkQueueWaitIdle(queue), "wait for presentation queue")
                                    if (presentResult == KHRSwapchain.VK_ERROR_OUT_OF_DATE_KHR) return frames
                                }
                                frames++
                            }
                            return frames
                        } finally {
                            VK10.vkDeviceWaitIdle(device)
                            VK10.vkDestroyFence(device, fence, null)
                        }
                    } finally {
                        for (index in 0 until renderSemaphoresCreated) VK10.vkDestroySemaphore(device, renderComplete[index], null)
                    }
                } finally {
                    VK10.vkDestroySemaphore(device, imageAvailable, null)
                }
            } finally {
                VK10.vkDestroyCommandPool(device, pool, null)
            }
        }
    }

    /** Defers acquisition while the window has no drawable framebuffer. */
    private fun waitForFramebuffer(window: Long): Boolean {
        val width = intArrayOf(0)
        val height = intArrayOf(0)
        while (!GLFW.glfwWindowShouldClose(window)) {
            GLFW.glfwGetFramebufferSize(window, width, height)
            if (width[0] > 0 && height[0] > 0) return true
            GLFW.glfwWaitEventsTimeout(0.05)
        }
        return false
    }

    private fun acquireImage(
        window: Long,
        device: VkDevice,
        swapchain: Long,
        semaphore: Long,
        imageIndex: java.nio.IntBuffer,
    ): Int {
        val deadline = System.nanoTime() + ACQUIRE_RETRY_LIMIT_NANOS
        while (true) {
            val code =
                KHRSwapchain.vkAcquireNextImageKHR(
                    device,
                    swapchain,
                    ACQUIRE_TIMEOUT_NANOS,
                    semaphore,
                    VK10.VK_NULL_HANDLE,
                    imageIndex,
                )
            if (code != VK10.VK_TIMEOUT && code != VK10.VK_NOT_READY) return code
            if (System.nanoTime() >= deadline || GLFW.glfwWindowShouldClose(window)) return code
            GLFW.glfwWaitEventsTimeout(0.01)
        }
    }

    private fun recordClear(
        commandBuffer: VkCommandBuffer,
        image: Long,
        initialized: Boolean,
        stack: MemoryStack,
    ) {
        val begin = VkCommandBufferBeginInfo.calloc(stack).sType(VK10.VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO)
        result(VK10.vkBeginCommandBuffer(commandBuffer, begin), "begin command buffer")
        val range =
            VkImageSubresourceRange
                .calloc(stack)
                .aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT)
                .baseMipLevel(0)
                .levelCount(1)
                .baseArrayLayer(0)
                .layerCount(1)
        val barriers = VkImageMemoryBarrier.calloc(1, stack)
        barriers[0]
            .sType(VK10.VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER)
            .oldLayout(if (initialized) KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR else VK10.VK_IMAGE_LAYOUT_UNDEFINED)
            .newLayout(VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL)
            .srcQueueFamilyIndex(VK10.VK_QUEUE_FAMILY_IGNORED)
            .dstQueueFamilyIndex(VK10.VK_QUEUE_FAMILY_IGNORED)
            .image(image)
            .subresourceRange(range)
            .srcAccessMask(0)
            .dstAccessMask(VK10.VK_ACCESS_TRANSFER_WRITE_BIT)
        VK10.vkCmdPipelineBarrier(
            commandBuffer,
            VK10.VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,
            VK10.VK_PIPELINE_STAGE_TRANSFER_BIT,
            0,
            null,
            null,
            barriers,
        )
        val clear =
            VkClearColorValue
                .calloc(stack)
                .float32(0, 0.10f)
                .float32(1, 0.18f)
                .float32(2, 0.27f)
                .float32(3, 1f)
        VK10.vkCmdClearColorImage(commandBuffer, image, VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, clear, range)
        barriers[0]
            .oldLayout(VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL)
            .newLayout(KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR)
            .srcAccessMask(VK10.VK_ACCESS_TRANSFER_WRITE_BIT)
            .dstAccessMask(0)
        VK10.vkCmdPipelineBarrier(
            commandBuffer,
            VK10.VK_PIPELINE_STAGE_TRANSFER_BIT,
            VK10.VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT,
            0,
            null,
            null,
            barriers,
        )
        result(VK10.vkEndCommandBuffer(commandBuffer), "end command buffer")
    }

    private fun result(
        code: Int,
        operation: String,
    ) {
        check(code == VK10.VK_SUCCESS) { "Could not $operation (VkResult $code)." }
    }
}
