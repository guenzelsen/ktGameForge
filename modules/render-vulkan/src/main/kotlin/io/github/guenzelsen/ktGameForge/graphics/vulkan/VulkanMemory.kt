package io.github.guenzelsen.ktGameForge.graphics.vulkan

import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkBufferCreateInfo
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkMemoryAllocateInfo
import org.lwjgl.vulkan.VkMemoryRequirements
import org.lwjgl.vulkan.VkPhysicalDevice
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties

/** Memory-type selection and small buffer allocations shared by Vulkan resources. */
internal object VulkanMemory {
    /** Host-visible memory that needs no explicit flush. */
    const val HOST_COHERENT = VK10.VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT or VK10.VK_MEMORY_PROPERTY_HOST_COHERENT_BIT

    /** A buffer and its dedicated allocation. */
    class Buffer(
        private val device: VkDevice,
        val handle: Long,
        val memory: Long,
        val size: Long,
    ) : AutoCloseable {
        override fun close() {
            VK10.vkDestroyBuffer(device, handle, null)
            VK10.vkFreeMemory(device, memory, null)
        }
    }

    /** Returns the first memory type in [allowed] that has every flag in [required]. */
    fun memoryType(
        physicalDevice: VkPhysicalDevice,
        allowed: Int,
        required: Int,
        stack: MemoryStack,
    ): Int {
        val properties = VkPhysicalDeviceMemoryProperties.calloc(stack)
        VK10.vkGetPhysicalDeviceMemoryProperties(physicalDevice, properties)
        return (0 until properties.memoryTypeCount()).firstOrNull { index ->
            allowed and (1 shl index) != 0 && properties.memoryTypes(index).propertyFlags() and required == required
        } ?: error("Vulkan device has no suitable memory type for flags $required")
    }

    /** Allocates and binds dedicated memory with [required] properties for [image]. */
    fun bindImage(
        device: VkDevice,
        physicalDevice: VkPhysicalDevice,
        image: Long,
        required: Int,
        stack: MemoryStack,
    ): Long {
        val requirements = VkMemoryRequirements.calloc(stack)
        VK10.vkGetImageMemoryRequirements(device, image, requirements)
        val allocation =
            VkMemoryAllocateInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO)
                .allocationSize(requirements.size())
                .memoryTypeIndex(memoryType(physicalDevice, requirements.memoryTypeBits(), required, stack))
        val output = stack.mallocLong(1)
        check(VK10.vkAllocateMemory(device, allocation, null, output) == VK10.VK_SUCCESS) { "Could not allocate image memory." }
        val memory = output[0]
        if (VK10.vkBindImageMemory(device, image, memory, 0) != VK10.VK_SUCCESS) {
            VK10.vkFreeMemory(device, memory, null)
            error("Could not bind image memory.")
        }
        return memory
    }

    /** Creates a buffer with dedicated memory; releases partial allocations on failure. */
    fun createBuffer(
        device: VkDevice,
        physicalDevice: VkPhysicalDevice,
        size: Long,
        usage: Int,
        required: Int,
    ): Buffer =
        MemoryStack.stackPush().use { stack ->
            val info =
                VkBufferCreateInfo
                    .calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO)
                    .size(size)
                    .usage(usage)
                    .sharingMode(VK10.VK_SHARING_MODE_EXCLUSIVE)
            val output = stack.mallocLong(1)
            check(VK10.vkCreateBuffer(device, info, null, output) == VK10.VK_SUCCESS) { "Could not create buffer." }
            val buffer = output[0]
            try {
                val requirements = VkMemoryRequirements.calloc(stack)
                VK10.vkGetBufferMemoryRequirements(device, buffer, requirements)
                val allocation =
                    VkMemoryAllocateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO)
                        .allocationSize(requirements.size())
                        .memoryTypeIndex(memoryType(physicalDevice, requirements.memoryTypeBits(), required, stack))
                check(VK10.vkAllocateMemory(device, allocation, null, output) == VK10.VK_SUCCESS) { "Could not allocate buffer memory." }
                val memory = output[0]
                if (VK10.vkBindBufferMemory(device, buffer, memory, 0) != VK10.VK_SUCCESS) {
                    VK10.vkFreeMemory(device, memory, null)
                    error("Could not bind buffer memory.")
                }
                Buffer(device, buffer, memory, size)
            } catch (error: Throwable) {
                VK10.vkDestroyBuffer(device, buffer, null)
                throw error
            }
        }
}
