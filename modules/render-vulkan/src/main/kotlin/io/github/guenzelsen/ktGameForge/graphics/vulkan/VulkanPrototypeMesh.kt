package io.github.guenzelsen.ktGameForge.graphics.vulkan

import io.github.guenzelsen.ktGameForge.graphics.resource.MaterialAlpha
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshData
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshResource
import org.joml.Vector3f
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkBufferCreateInfo
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkMemoryAllocateInfo
import org.lwjgl.vulkan.VkMemoryRequirements
import org.lwjgl.vulkan.VkPhysicalDevice
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties

/** Uploads indexed CPU geometry as an interleaved Vulkan vertex buffer. */
internal class VulkanPrototypeMesh(
    private val device: VkDevice,
    physicalDevice: VkPhysicalDevice,
    data: MeshData = prototypeQuad(),
) : MeshResource {
    private companion object {
        fun prototypeQuad() =
            MeshData(
                positions = floatArrayOf(-1f, -1f, 0f, 1f, -1f, 0f, 1f, 1f, 0f, -1f, 1f, 0f),
                texCoords = floatArrayOf(0f, 1f, 1f, 1f, 1f, 0f, 0f, 0f),
                normals = floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f),
                indices = intArrayOf(0, 1, 2, 0, 2, 3),
            )

        const val FLOATS_PER_VERTEX = 8
    }

    override val min = Vector3f(Float.POSITIVE_INFINITY)
    override val max = Vector3f(Float.NEGATIVE_INFINITY)
    override val color = Vector3f(data.color)
    override val importedTexture: String? = data.importedTexture
    override val importedNormalTexture: String? = data.material?.normalTexture
    override val importedAlpha: MaterialAlpha = data.material?.alpha ?: MaterialAlpha()
    val vertexCount = data.indices.size
    var buffer = VK10.VK_NULL_HANDLE
        private set
    private var memory = VK10.VK_NULL_HANDLE

    init {
        try {
            require(data.positions.isNotEmpty() && data.positions.size % 3 == 0) { "Mesh positions must contain 3 floats per vertex." }
            require(data.texCoords.size == data.positions.size / 3 * 2) { "Mesh UV count does not match positions." }
            require(data.normals.size == data.positions.size) { "Mesh normal count does not match positions." }
            require(data.indices.isNotEmpty() && data.indices.size % 3 == 0) { "Mesh indices must contain triangles." }
            val vertices = FloatArray(vertexCount * FLOATS_PER_VERTEX)
            for ((drawIndex, sourceIndex) in data.indices.withIndex()) {
                require(sourceIndex in 0 until data.positions.size / 3) { "Mesh index $sourceIndex is out of bounds." }
                val sourcePosition = sourceIndex * 3
                val sourceUv = sourceIndex * 2
                val destination = drawIndex * FLOATS_PER_VERTEX
                for (axis in 0..2) vertices[destination + axis] = data.positions[sourcePosition + axis]
                vertices[destination + 3] = data.texCoords[sourceUv]
                vertices[destination + 4] = data.texCoords[sourceUv + 1]
                for (axis in 0..2) vertices[destination + 5 + axis] = data.normals[sourcePosition + axis]
            }
            for (index in data.positions.indices step 3) {
                min.min(Vector3f(data.positions[index], data.positions[index + 1], data.positions[index + 2]))
                max.max(Vector3f(data.positions[index], data.positions[index + 1], data.positions[index + 2]))
            }
            MemoryStack.stackPush().use { stack ->
                val bytes = (vertices.size * Float.SIZE_BYTES).toLong()
                val info =
                    VkBufferCreateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO)
                        .size(bytes)
                        .usage(VK10.VK_BUFFER_USAGE_VERTEX_BUFFER_BIT)
                        .sharingMode(VK10.VK_SHARING_MODE_EXCLUSIVE)
                val output = stack.mallocLong(1)
                result(VK10.vkCreateBuffer(device, info, null, output), "create prototype vertex buffer")
                buffer = output[0]
                val requirements = VkMemoryRequirements.calloc(stack)
                VK10.vkGetBufferMemoryRequirements(device, buffer, requirements)
                val properties = VkPhysicalDeviceMemoryProperties.calloc(stack)
                VK10.vkGetPhysicalDeviceMemoryProperties(physicalDevice, properties)
                val requiredFlags = VK10.VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT or VK10.VK_MEMORY_PROPERTY_HOST_COHERENT_BIT
                val memoryType =
                    (0 until properties.memoryTypeCount()).firstOrNull { index ->
                        requirements.memoryTypeBits() and (1 shl index) != 0 &&
                            properties.memoryTypes(index).propertyFlags() and requiredFlags == requiredFlags
                    } ?: error("No host-visible coherent Vulkan memory is available for prototype vertices.")
                val allocation =
                    VkMemoryAllocateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO)
                        .allocationSize(requirements.size())
                        .memoryTypeIndex(memoryType)
                result(VK10.vkAllocateMemory(device, allocation, null, output), "allocate prototype vertex memory")
                memory = output[0]
                result(VK10.vkBindBufferMemory(device, buffer, memory, 0), "bind prototype vertex memory")
                val mapped = stack.mallocPointer(1)
                result(VK10.vkMapMemory(device, memory, 0, bytes, 0, mapped), "map prototype vertices")
                try {
                    MemoryUtil.memByteBuffer(mapped[0], bytes.toInt()).asFloatBuffer().put(vertices)
                } finally {
                    VK10.vkUnmapMemory(device, memory)
                }
            }
        } catch (error: Throwable) {
            close()
            throw error
        }
    }

    override fun close() {
        if (buffer != VK10.VK_NULL_HANDLE) result(VK10.vkDeviceWaitIdle(device), "wait before releasing mesh")
        if (buffer != VK10.VK_NULL_HANDLE) VK10.vkDestroyBuffer(device, buffer, null)
        if (memory != VK10.VK_NULL_HANDLE) VK10.vkFreeMemory(device, memory, null)
        buffer = VK10.VK_NULL_HANDLE
        memory = VK10.VK_NULL_HANDLE
    }

    private fun result(
        code: Int,
        operation: String,
    ) {
        check(code == VK10.VK_SUCCESS) { "Could not $operation (VkResult $code)." }
    }
}
