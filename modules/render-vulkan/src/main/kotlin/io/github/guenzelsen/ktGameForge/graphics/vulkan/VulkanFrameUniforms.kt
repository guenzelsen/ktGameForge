package io.github.guenzelsen.ktGameForge.graphics.vulkan

import io.github.guenzelsen.ktGameForge.graphics.SceneLighting
import org.joml.Matrix4f
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkDescriptorBufferInfo
import org.lwjgl.vulkan.VkDescriptorImageInfo
import org.lwjgl.vulkan.VkDescriptorPoolCreateInfo
import org.lwjgl.vulkan.VkDescriptorPoolSize
import org.lwjgl.vulkan.VkDescriptorSetAllocateInfo
import org.lwjgl.vulkan.VkDescriptorSetLayoutBinding
import org.lwjgl.vulkan.VkDescriptorSetLayoutCreateInfo
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkPhysicalDevice
import org.lwjgl.vulkan.VkWriteDescriptorSet
import java.nio.ByteBuffer

/**
 * Owns descriptor set 0 of the scene pipelines: one persistently mapped `Frame` uniform buffer and shadow-map
 * binding per frame-in-flight slot.
 *
 * A slot's buffer and set are rewritten only while recording that slot, after its previous submission's fence
 * has signalled, so in-flight frames never observe a partial update.
 */
internal class VulkanFrameUniforms(
    private val device: VkDevice,
    physicalDevice: VkPhysicalDevice,
    private val slots: Int,
) : AutoCloseable {
    companion object {
        private const val MATRIX_BYTES = 16 * Float.SIZE_BYTES
        private const val VECTOR_BYTES = 4 * Float.SIZE_BYTES
        const val VIEW_PROJECTION_OFFSET = 0
        const val LIGHT_MATRIX_OFFSET = VIEW_PROJECTION_OFFSET + MATRIX_BYTES
        const val VIEW_POSITION_OFFSET = LIGHT_MATRIX_OFFSET + MATRIX_BYTES
        const val COUNTS_OFFSET = VIEW_POSITION_OFFSET + VECTOR_BYTES
        const val PARAMETERS_OFFSET = COUNTS_OFFSET + VECTOR_BYTES
        const val LIGHT_POSITION_OFFSET = PARAMETERS_OFFSET + VECTOR_BYTES
        const val LIGHT_DIRECTION_OFFSET = LIGHT_POSITION_OFFSET + SceneLighting.MAX_LIGHTS * VECTOR_BYTES
        const val LIGHT_COLOR_OFFSET = LIGHT_DIRECTION_OFFSET + SceneLighting.MAX_LIGHTS * VECTOR_BYTES

        /** `fogColor`: sRGB rgb, with 1 in w when fog is enabled. */
        const val FOG_COLOR_OFFSET = LIGHT_COLOR_OFFSET + SceneLighting.MAX_LIGHTS * VECTOR_BYTES

        /** `fogRange`: start in x, end in y. */
        const val FOG_RANGE_OFFSET = FOG_COLOR_OFFSET + VECTOR_BYTES

        /** std140 size of the `Frame` block declared in the scene shaders. */
        const val SIZE = FOG_RANGE_OFFSET + VECTOR_BYTES

        /** Light-kind codes stored in `lightPosition[i].w`. */
        const val DIRECTIONAL_KIND = 0f
        const val POINT_KIND = 1f
        private const val UNIFORM_BINDING = 0
        private const val SHADOW_BINDING = 1

        /** Writes [frame] into [target] using the shader's std140 layout. */
        fun pack(
            frame: VulkanSceneFrame,
            target: ByteBuffer,
        ) {
            val lighting = frame.lighting
            val lights = lighting?.lights.orEmpty()
            frame.viewProjection.get(VIEW_PROJECTION_OFFSET, target)
            (lighting?.lightMatrix ?: Matrix4f()).get(LIGHT_MATRIX_OFFSET, target)
            frame.viewPosition.get(VIEW_POSITION_OFFSET, target)
            target.putInt(COUNTS_OFFSET, lights.size)
            target.putInt(COUNTS_OFFSET + Int.SIZE_BYTES, if (frame.castsShadows) lighting!!.shadowIndex else SceneLighting.NO_SHADOW)
            target.putFloat(PARAMETERS_OFFSET, frame.shadowBias)
            target.putFloat(PARAMETERS_OFFSET + Float.SIZE_BYTES, SceneLighting.AMBIENT)
            lights.forEachIndexed { index, light ->
                val position = LIGHT_POSITION_OFFSET + index * VECTOR_BYTES
                light.position.get(position, target)
                target.putFloat(position + 3 * Float.SIZE_BYTES, if (light.directional) DIRECTIONAL_KIND else POINT_KIND)
                val direction = LIGHT_DIRECTION_OFFSET + index * VECTOR_BYTES
                light.direction.get(direction, target)
                target.putFloat(direction + 3 * Float.SIZE_BYTES, light.range)
                light.color.get(LIGHT_COLOR_OFFSET + index * VECTOR_BYTES, target)
            }
            val fog = frame.fog
            fog.color.forEachIndexed { index, value -> target.putFloat(FOG_COLOR_OFFSET + index * Float.SIZE_BYTES, value) }
            target.putFloat(FOG_COLOR_OFFSET + 3 * Float.SIZE_BYTES, if (fog.enabled) 1f else 0f)
            target.putFloat(FOG_RANGE_OFFSET, fog.start)
            target.putFloat(FOG_RANGE_OFFSET + Float.SIZE_BYTES, fog.end)
        }
    }

    var layout = VK10.VK_NULL_HANDLE
        private set
    private var pool = VK10.VK_NULL_HANDLE
    private val buffers = ArrayList<VulkanMemory.Buffer>()
    private val mapped = ArrayList<ByteBuffer>()
    private val sets = LongArray(slots)
    private val boundShadowViews = LongArray(slots)

    init {
        try {
            MemoryStack.stackPush().use { stack ->
                val bindings = VkDescriptorSetLayoutBinding.calloc(2, stack)
                bindings[0]
                    .binding(UNIFORM_BINDING)
                    .descriptorType(VK10.VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER)
                    .descriptorCount(1)
                    .stageFlags(VK10.VK_SHADER_STAGE_VERTEX_BIT or VK10.VK_SHADER_STAGE_FRAGMENT_BIT)
                bindings[1]
                    .binding(SHADOW_BINDING)
                    .descriptorType(VK10.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                    .descriptorCount(1)
                    .stageFlags(VK10.VK_SHADER_STAGE_FRAGMENT_BIT)
                val layoutInfo =
                    VkDescriptorSetLayoutCreateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO)
                        .pBindings(bindings)
                val output = stack.mallocLong(1)
                result(VK10.vkCreateDescriptorSetLayout(device, layoutInfo, null, output), "create frame descriptor layout")
                layout = output[0]
                val sizes = VkDescriptorPoolSize.calloc(2, stack)
                sizes[0].type(VK10.VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER).descriptorCount(slots)
                sizes[1].type(VK10.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER).descriptorCount(slots)
                val poolInfo =
                    VkDescriptorPoolCreateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO)
                        .maxSets(slots)
                        .pPoolSizes(sizes)
                result(VK10.vkCreateDescriptorPool(device, poolInfo, null, output), "create frame descriptor pool")
                pool = output[0]
                val layouts = stack.mallocLong(slots)
                repeat(slots) { layouts.put(it, layout) }
                val allocation =
                    VkDescriptorSetAllocateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO)
                        .descriptorPool(pool)
                        .pSetLayouts(layouts)
                val allocated = stack.mallocLong(slots)
                result(VK10.vkAllocateDescriptorSets(device, allocation, allocated), "allocate frame descriptor sets")
                for (slot in 0 until slots) {
                    sets[slot] = allocated[slot]
                    val buffer =
                        VulkanMemory.createBuffer(
                            device,
                            physicalDevice,
                            SIZE.toLong(),
                            VK10.VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT,
                            VulkanMemory.HOST_COHERENT,
                        )
                    buffers.add(buffer)
                    val pointer = stack.mallocPointer(1)
                    result(VK10.vkMapMemory(device, buffer.memory, 0, SIZE.toLong(), 0, pointer), "map frame uniforms")
                    mapped.add(MemoryUtil.memByteBuffer(pointer[0], SIZE))
                    val bufferInfo = VkDescriptorBufferInfo.calloc(1, stack)
                    bufferInfo[0].buffer(buffer.handle).offset(0).range(SIZE.toLong())
                    val write = VkWriteDescriptorSet.calloc(1, stack)
                    write[0]
                        .sType(VK10.VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET)
                        .dstSet(sets[slot])
                        .dstBinding(UNIFORM_BINDING)
                        .dstArrayElement(0)
                        .descriptorType(VK10.VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER)
                        .descriptorCount(1)
                        .pBufferInfo(bufferInfo)
                    VK10.vkUpdateDescriptorSets(device, write, null)
                }
            }
        } catch (error: Throwable) {
            close()
            throw error
        }
    }

    /** Writes [frame] into [slot]'s buffer, rebinds the shadow map if it changed, and returns the slot's set. */
    fun update(
        slot: Int,
        frame: VulkanSceneFrame,
        shadowView: Long,
        shadowSampler: Long,
    ): Long {
        pack(frame, mapped[slot])
        if (boundShadowViews[slot] != shadowView) {
            MemoryStack.stackPush().use { stack ->
                val imageInfo = VkDescriptorImageInfo.calloc(1, stack)
                imageInfo[0]
                    .sampler(shadowSampler)
                    .imageView(shadowView)
                    .imageLayout(VK10.VK_IMAGE_LAYOUT_DEPTH_STENCIL_READ_ONLY_OPTIMAL)
                val write = VkWriteDescriptorSet.calloc(1, stack)
                write[0]
                    .sType(VK10.VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET)
                    .dstSet(sets[slot])
                    .dstBinding(SHADOW_BINDING)
                    .dstArrayElement(0)
                    .descriptorType(VK10.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                    .descriptorCount(1)
                    .pImageInfo(imageInfo)
                VK10.vkUpdateDescriptorSets(device, write, null)
            }
            boundShadowViews[slot] = shadowView
        }
        return sets[slot]
    }

    /** Forces every slot to rebind the shadow map, for when a replaced view's handle could be reused. */
    fun invalidateShadowBindings() = boundShadowViews.fill(VK10.VK_NULL_HANDLE)

    override fun close() {
        buffers.forEachIndexed { index, buffer ->
            if (index < mapped.size) VK10.vkUnmapMemory(device, buffer.memory)
            buffer.close()
        }
        mapped.clear()
        buffers.clear()
        if (pool != VK10.VK_NULL_HANDLE) VK10.vkDestroyDescriptorPool(device, pool, null)
        if (layout != VK10.VK_NULL_HANDLE) VK10.vkDestroyDescriptorSetLayout(device, layout, null)
        pool = VK10.VK_NULL_HANDLE
        layout = VK10.VK_NULL_HANDLE
    }

    private fun result(
        code: Int,
        operation: String,
    ) {
        check(code == VK10.VK_SUCCESS) { "Could not $operation (VkResult $code)." }
    }
}
