package io.github.guenzelsen.ktGameForge.graphics.vulkan

import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkCommandBuffer
import org.lwjgl.vulkan.VkCommandBufferAllocateInfo
import org.lwjgl.vulkan.VkCommandBufferBeginInfo
import org.lwjgl.vulkan.VkCommandPoolCreateInfo
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkQueue
import org.lwjgl.vulkan.VkSubmitInfo

/** Blocking one-time command submission for uploads outside the frame loop. */
internal object VulkanCommands {
    /** Records [record] into a transient command buffer, submits it, and waits for the queue to finish. */
    fun submitOnce(
        device: VkDevice,
        queue: VkQueue,
        queueFamily: Int,
        record: (VkCommandBuffer, MemoryStack) -> Unit,
    ) {
        MemoryStack.stackPush().use { stack ->
            val poolInfo =
                VkCommandPoolCreateInfo
                    .calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO)
                    .queueFamilyIndex(queueFamily)
                    .flags(VK10.VK_COMMAND_POOL_CREATE_TRANSIENT_BIT)
            val output = stack.mallocLong(1)
            result(VK10.vkCreateCommandPool(device, poolInfo, null, output), "create upload command pool")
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
                result(VK10.vkAllocateCommandBuffers(device, allocation, pointer), "allocate upload command buffer")
                val commandBuffer = VkCommandBuffer(pointer[0], device)
                val begin =
                    VkCommandBufferBeginInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO)
                        .flags(VK10.VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT)
                result(VK10.vkBeginCommandBuffer(commandBuffer, begin), "begin upload")
                record(commandBuffer, stack)
                result(VK10.vkEndCommandBuffer(commandBuffer), "end upload")
                val submit =
                    VkSubmitInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_SUBMIT_INFO)
                        .pCommandBuffers(stack.pointers(commandBuffer.address()))
                result(VK10.vkQueueSubmit(queue, submit, VK10.VK_NULL_HANDLE), "submit upload")
                result(VK10.vkQueueWaitIdle(queue), "finish upload")
            } finally {
                VK10.vkDestroyCommandPool(device, pool, null)
            }
        }
    }

    private fun result(
        code: Int,
        operation: String,
    ) {
        check(code == VK10.VK_SUCCESS) { "Could not $operation (VkResult $code)." }
    }
}
