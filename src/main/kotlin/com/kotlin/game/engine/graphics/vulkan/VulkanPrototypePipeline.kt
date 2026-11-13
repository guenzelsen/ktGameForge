package com.kotlin.game.engine.graphics.vulkan

import org.joml.Matrix4f
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.KHRSwapchain
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkAttachmentDescription
import org.lwjgl.vulkan.VkAttachmentReference
import org.lwjgl.vulkan.VkClearValue
import org.lwjgl.vulkan.VkCommandBuffer
import org.lwjgl.vulkan.VkCommandBufferBeginInfo
import org.lwjgl.vulkan.VkDescriptorImageInfo
import org.lwjgl.vulkan.VkDescriptorPoolCreateInfo
import org.lwjgl.vulkan.VkDescriptorPoolSize
import org.lwjgl.vulkan.VkDescriptorSetAllocateInfo
import org.lwjgl.vulkan.VkDescriptorSetLayoutBinding
import org.lwjgl.vulkan.VkDescriptorSetLayoutCreateInfo
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkFramebufferCreateInfo
import org.lwjgl.vulkan.VkGraphicsPipelineCreateInfo
import org.lwjgl.vulkan.VkImageMemoryBarrier
import org.lwjgl.vulkan.VkImageViewCreateInfo
import org.lwjgl.vulkan.VkPhysicalDevice
import org.lwjgl.vulkan.VkPipelineColorBlendAttachmentState
import org.lwjgl.vulkan.VkPipelineColorBlendStateCreateInfo
import org.lwjgl.vulkan.VkPipelineDepthStencilStateCreateInfo
import org.lwjgl.vulkan.VkPipelineDynamicStateCreateInfo
import org.lwjgl.vulkan.VkPipelineInputAssemblyStateCreateInfo
import org.lwjgl.vulkan.VkPipelineLayoutCreateInfo
import org.lwjgl.vulkan.VkPipelineMultisampleStateCreateInfo
import org.lwjgl.vulkan.VkPipelineRasterizationStateCreateInfo
import org.lwjgl.vulkan.VkPipelineShaderStageCreateInfo
import org.lwjgl.vulkan.VkPipelineVertexInputStateCreateInfo
import org.lwjgl.vulkan.VkPipelineViewportStateCreateInfo
import org.lwjgl.vulkan.VkPushConstantRange
import org.lwjgl.vulkan.VkRect2D
import org.lwjgl.vulkan.VkRenderPassBeginInfo
import org.lwjgl.vulkan.VkRenderPassCreateInfo
import org.lwjgl.vulkan.VkShaderModuleCreateInfo
import org.lwjgl.vulkan.VkSubpassDependency
import org.lwjgl.vulkan.VkSubpassDescription
import org.lwjgl.vulkan.VkVertexInputAttributeDescription
import org.lwjgl.vulkan.VkVertexInputBindingDescription
import org.lwjgl.vulkan.VkViewport
import org.lwjgl.vulkan.VkWriteDescriptorSet
import java.util.IdentityHashMap

/**
 * Owns the scene pipeline, its offscreen viewport target, and the swapchain framebuffers used by the GUI pass.
 *
 * Viewport and swapchain sizes change independently: [resizeViewport] replaces only the offscreen target and
 * [replaceSwapchain] replaces only swapchain views and framebuffers, so shaders, the pipeline, and texture
 * descriptors survive both.
 */
internal class VulkanPrototypePipeline(
    private val device: VkDevice,
    private val physicalDevice: VkPhysicalDevice,
    swapchain: Long,
    private val format: Int,
    width: Int,
    height: Int,
    private val texture: VulkanPrototypeTexture,
    private var swapchainWidth: Int = width,
    private var swapchainHeight: Int = height,
    /** Format of the sampled offscreen scene image, independent of the swapchain format. */
    val sceneFormat: Int = VulkanFormats.SCENE_FORMAT,
) : AutoCloseable {
    private companion object {
        const val VERTEX_SHADER = "/shaders/vulkan/prototype.vert.spv"
        const val FRAGMENT_SHADER = "/shaders/vulkan/prototype.frag.spv"
        const val PUSH_CONSTANT_BYTES = 28 * Float.SIZE_BYTES
        const val FLOATS_PER_VERTEX = 8
        const val UV_OFFSET_FLOATS = 3
        const val NORMAL_OFFSET_FLOATS = 5
        /** Descriptor sets per pool; a full pool is followed by a new one instead of failing. */
        const val TEXTURES_PER_POOL = 64
        val CLEAR_COLOR = floatArrayOf(0.10f, 0.18f, 0.27f, 1f)
    }

    private var renderPass = VK10.VK_NULL_HANDLE
    private var offscreenRenderPass = VK10.VK_NULL_HANDLE
    private var pipelineLayout = VK10.VK_NULL_HANDLE
    private var pipeline = VK10.VK_NULL_HANDLE
    private var descriptorLayout = VK10.VK_NULL_HANDLE
    private val descriptorPools = mutableListOf<Long>()
    private val poolUsage = mutableMapOf<Long, Int>()
    private var descriptorSet = VK10.VK_NULL_HANDLE
    private val textureDescriptors = IdentityHashMap<VulkanPrototypeTexture, TextureDescriptor>()
    private var mesh: VulkanPrototypeMesh? = null
    private var target: VulkanViewportTarget? = null
    private var imageViews = LongArray(0)
    private var swapchainImages = LongArray(0)
    private var framebuffers = LongArray(0)

    private data class TextureDescriptor(val pool: Long, val set: Long)

    val renderPassHandle: Long get() = renderPass
    val previewImageView: Long get() = checkNotNull(target).imageView
    val previewSampler: Long get() = checkNotNull(target).sampler
    val previewImage: Long get() = checkNotNull(target).image
    val viewportWidth: Int get() = checkNotNull(target).width
    val viewportHeight: Int get() = checkNotNull(target).height
    val prototypeMesh: VulkanPrototypeMesh get() = checkNotNull(mesh)

    init {
        try {
            MemoryStack.stackPush().use { stack ->
                mesh = VulkanPrototypeMesh(device, physicalDevice)
                renderPass = createRenderPass(stack, sampled = false)
                offscreenRenderPass = createRenderPass(stack, sampled = true)
                target = VulkanViewportTarget(device, physicalDevice, offscreenRenderPass, sceneFormat, width, height)
                createSwapchainTargets(swapchain, stack)
                createDescriptors(stack)
                createPipeline(stack)
            }
        } catch (error: Throwable) {
            close()
            throw error
        }
    }

    /**
     * Installs a new offscreen target and returns the previous one.
     *
     * The caller owns the returned target and must close it only after frames that used it have completed.
     */
    fun resizeViewport(width: Int, height: Int): VulkanViewportTarget {
        val replacement = VulkanViewportTarget(device, physicalDevice, offscreenRenderPass, sceneFormat, width, height)
        val previous = checkNotNull(target)
        target = replacement
        return previous
    }

    /** Replaces swapchain image views and framebuffers; the caller must have waited for the device to idle. */
    fun replaceSwapchain(swapchain: Long, width: Int, height: Int) {
        destroySwapchainTargets()
        swapchainWidth = width
        swapchainHeight = height
        MemoryStack.stackPush().use { stack -> createSwapchainTargets(swapchain, stack) }
    }

    /** Records the scene into the offscreen target, then the swapchain pass for [drawOverlay]. */
    fun record(
        commandBuffer: VkCommandBuffer,
        imageIndex: Int,
        camera: Matrix4f,
        stack: MemoryStack,
        draws: List<VulkanMeshDraw> = listOf(VulkanMeshDraw(checkNotNull(mesh), Matrix4f())),
        drawOverlay: ((VkCommandBuffer, MemoryStack) -> Unit)? = null,
        afterRender: ((VkCommandBuffer, Long, MemoryStack) -> Unit)? = null,
    ) {
        val viewportTarget = checkNotNull(target)
        val begin = VkCommandBufferBeginInfo.calloc(stack)
            .sType(VK10.VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO)
        result(VK10.vkBeginCommandBuffer(commandBuffer, begin), "begin mesh command buffer")
        val area = VkRect2D.calloc(stack)
        area.offset().set(0, 0)
        area.extent().set(viewportTarget.width, viewportTarget.height)
        val clear = VkClearValue.calloc(2, stack)
        clear[0].color().float32(0, CLEAR_COLOR[0]).float32(1, CLEAR_COLOR[1]).float32(2, CLEAR_COLOR[2]).float32(3, CLEAR_COLOR[3])
        clear[1].depthStencil().depth(1f).stencil(0)
        val renderPassInfo = VkRenderPassBeginInfo.calloc(stack)
            .sType(VK10.VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO)
            .renderPass(offscreenRenderPass)
            .framebuffer(viewportTarget.framebuffer)
            .renderArea(area)
            .pClearValues(clear)
        VK10.vkCmdBeginRenderPass(commandBuffer, renderPassInfo, VK10.VK_SUBPASS_CONTENTS_INLINE)
        VK10.vkCmdBindPipeline(commandBuffer, VK10.VK_PIPELINE_BIND_POINT_GRAPHICS, pipeline)
        val viewport = VkViewport.calloc(1, stack)
        viewport[0].x(0f).y(0f).width(viewportTarget.width.toFloat()).height(viewportTarget.height.toFloat())
            .minDepth(0f).maxDepth(1f)
        VK10.vkCmdSetViewport(commandBuffer, 0, viewport)
        VK10.vkCmdSetScissor(commandBuffer, 0, VkRect2D.calloc(1, stack).put(0, area))
        val transform = stack.malloc(PUSH_CONSTANT_BYTES)
        for (draw in draws) {
            val textureSet = draw.texture?.let { textureDescriptors[it]?.set ?: registerTexture(it, stack) } ?: descriptorSet
            VK10.vkCmdBindDescriptorSets(commandBuffer, VK10.VK_PIPELINE_BIND_POINT_GRAPHICS,
                pipelineLayout, 0, stack.longs(textureSet), null)
            VK10.vkCmdBindVertexBuffers(commandBuffer, 0, stack.longs(draw.mesh.buffer), stack.longs(0))
            val values = transform.asFloatBuffer()
            values.put(Matrix4f(camera).mul(draw.model).get(FloatArray(16)))
                .put(draw.tint.x).put(draw.tint.y).put(draw.tint.z).put(1f)
                .put(draw.lightDirection.x).put(draw.lightDirection.y).put(draw.lightDirection.z).put(0f)
                .put(draw.lightColor.x).put(draw.lightColor.y).put(draw.lightColor.z).put(draw.ambient)
            VK10.vkCmdPushConstants(commandBuffer, pipelineLayout,
                VK10.VK_SHADER_STAGE_VERTEX_BIT or VK10.VK_SHADER_STAGE_FRAGMENT_BIT, 0, transform)
            VK10.vkCmdDraw(commandBuffer, draw.mesh.vertexCount, 1, 0, 0)
        }
        VK10.vkCmdEndRenderPass(commandBuffer)
        val barrier = VkImageMemoryBarrier.calloc(1, stack)
        barrier[0].sType(VK10.VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER)
            .oldLayout(VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
            .newLayout(VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
            .srcQueueFamilyIndex(VK10.VK_QUEUE_FAMILY_IGNORED)
            .dstQueueFamilyIndex(VK10.VK_QUEUE_FAMILY_IGNORED)
            .image(viewportTarget.image)
            .srcAccessMask(VK10.VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT)
            .dstAccessMask(VK10.VK_ACCESS_SHADER_READ_BIT)
        barrier[0].subresourceRange().aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT)
            .baseMipLevel(0).levelCount(1).baseArrayLayer(0).layerCount(1)
        VK10.vkCmdPipelineBarrier(commandBuffer, VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT,
            VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT, 0, null, null, barrier)
        area.extent().set(swapchainWidth, swapchainHeight)
        renderPassInfo.renderPass(renderPass).framebuffer(framebuffers[imageIndex]).renderArea(area)
        VK10.vkCmdBeginRenderPass(commandBuffer, renderPassInfo, VK10.VK_SUBPASS_CONTENTS_INLINE)
        drawOverlay?.invoke(commandBuffer, stack)
        VK10.vkCmdEndRenderPass(commandBuffer)
        afterRender?.invoke(commandBuffer, swapchainImages[imageIndex], stack)
        result(VK10.vkEndCommandBuffer(commandBuffer), "end mesh command buffer")
    }

    private fun createSwapchainTargets(swapchain: Long, stack: MemoryStack) {
        val count = stack.mallocInt(1)
        result(KHRSwapchain.vkGetSwapchainImagesKHR(device, swapchain, count, null), "count swapchain images")
        val images = stack.mallocLong(count[0])
        result(KHRSwapchain.vkGetSwapchainImagesKHR(device, swapchain, count, images), "get swapchain images")
        swapchainImages = LongArray(count[0]) { images[it] }
        imageViews = LongArray(count[0])
        framebuffers = LongArray(count[0])
        for (index in imageViews.indices) imageViews[index] = createImageView(images[index], stack)
        for (index in framebuffers.indices) framebuffers[index] = createSwapchainFramebuffer(imageViews[index], stack)
    }

    private fun destroySwapchainTargets() {
        framebuffers.filter { it != VK10.VK_NULL_HANDLE }.forEach { VK10.vkDestroyFramebuffer(device, it, null) }
        imageViews.filter { it != VK10.VK_NULL_HANDLE }.forEach { VK10.vkDestroyImageView(device, it, null) }
        framebuffers = LongArray(0)
        imageViews = LongArray(0)
        swapchainImages = LongArray(0)
    }

    private fun createDescriptors(stack: MemoryStack) {
        val bindings = VkDescriptorSetLayoutBinding.calloc(1, stack)
        bindings[0].binding(0).descriptorType(VK10.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
            .descriptorCount(1).stageFlags(VK10.VK_SHADER_STAGE_FRAGMENT_BIT)
        val layoutInfo = VkDescriptorSetLayoutCreateInfo.calloc(stack)
            .sType(VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO)
            .pBindings(bindings)
        val output = stack.mallocLong(1)
        result(VK10.vkCreateDescriptorSetLayout(device, layoutInfo, null, output), "create texture descriptor layout")
        descriptorLayout = output[0]
        descriptorSet = allocateTextureSet(texture, stack).set
    }

    private fun createDescriptorPool(stack: MemoryStack): Long {
        val poolSizes = VkDescriptorPoolSize.calloc(1, stack)
        poolSizes[0].type(VK10.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER).descriptorCount(TEXTURES_PER_POOL)
        val poolInfo = VkDescriptorPoolCreateInfo.calloc(stack)
            .sType(VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO)
            .flags(VK10.VK_DESCRIPTOR_POOL_CREATE_FREE_DESCRIPTOR_SET_BIT)
            .maxSets(TEXTURES_PER_POOL)
            .pPoolSizes(poolSizes)
        val output = stack.mallocLong(1)
        result(VK10.vkCreateDescriptorPool(device, poolInfo, null, output), "create texture descriptor pool")
        descriptorPools.add(output[0])
        poolUsage[output[0]] = 0
        return output[0]
    }

    /** Allocates from the first pool with room, adding a pool when all are full. */
    private fun allocateTextureSet(sampled: VulkanPrototypeTexture, stack: MemoryStack): TextureDescriptor {
        val pool = descriptorPools.firstOrNull { checkNotNull(poolUsage[it]) < TEXTURES_PER_POOL }
            ?: createDescriptorPool(stack)
        val allocation = VkDescriptorSetAllocateInfo.calloc(stack)
            .sType(VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO)
            .descriptorPool(pool)
            .pSetLayouts(stack.longs(descriptorLayout))
        val output = stack.mallocLong(1)
        result(VK10.vkAllocateDescriptorSets(device, allocation, output), "allocate texture descriptor set")
        poolUsage[pool] = checkNotNull(poolUsage[pool]) + 1
        val imageInfo = VkDescriptorImageInfo.calloc(1, stack)
        imageInfo[0].sampler(sampled.sampler).imageView(sampled.imageView)
            .imageLayout(VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
        val write = VkWriteDescriptorSet.calloc(1, stack)
        write[0].sType(VK10.VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET)
            .dstSet(output[0]).dstBinding(0).dstArrayElement(0)
            .descriptorType(VK10.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
            .descriptorCount(1).pImageInfo(imageInfo)
        VK10.vkUpdateDescriptorSets(device, write, null)
        return TextureDescriptor(pool, output[0])
    }

    private fun registerTexture(sampled: VulkanPrototypeTexture, stack: MemoryStack): Long {
        val descriptor = allocateTextureSet(sampled, stack)
        textureDescriptors[sampled] = descriptor
        return descriptor.set
    }

    /** Retires a material descriptor before its image is replaced or released. */
    fun retireTexture(texture: VulkanPrototypeTexture) {
        val descriptor = textureDescriptors.remove(texture) ?: return
        result(VK10.vkDeviceWaitIdle(device), "wait before retiring a texture descriptor")
        MemoryStack.stackPush().use { stack ->
            result(VK10.vkFreeDescriptorSets(device, descriptor.pool, stack.longs(descriptor.set)),
                "free retired texture descriptor")
        }
        poolUsage[descriptor.pool] = checkNotNull(poolUsage[descriptor.pool]) - 1
    }

    private fun createImageView(image: Long, stack: MemoryStack): Long {
        val info = VkImageViewCreateInfo.calloc(stack)
            .sType(VK10.VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO)
            .image(image)
            .viewType(VK10.VK_IMAGE_VIEW_TYPE_2D)
            .format(format)
        info.subresourceRange().aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT)
            .baseMipLevel(0).levelCount(1).baseArrayLayer(0).layerCount(1)
        val output = stack.mallocLong(1)
        result(VK10.vkCreateImageView(device, info, null, output), "create swapchain image view")
        return output[0]
    }

    private fun createRenderPass(stack: MemoryStack, sampled: Boolean): Long {
        val attachments = VkAttachmentDescription.calloc(if (sampled) 2 else 1, stack)
        attachments[0].format(if (sampled) sceneFormat else format).samples(VK10.VK_SAMPLE_COUNT_1_BIT)
            .loadOp(VK10.VK_ATTACHMENT_LOAD_OP_CLEAR)
            .storeOp(VK10.VK_ATTACHMENT_STORE_OP_STORE)
            .stencilLoadOp(VK10.VK_ATTACHMENT_LOAD_OP_DONT_CARE)
            .stencilStoreOp(VK10.VK_ATTACHMENT_STORE_OP_DONT_CARE)
            .initialLayout(VK10.VK_IMAGE_LAYOUT_UNDEFINED)
            .finalLayout(if (sampled) VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL else KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR)
        if (sampled) attachments[1].format(VulkanPrototypeDepth.FORMAT).samples(VK10.VK_SAMPLE_COUNT_1_BIT)
            .loadOp(VK10.VK_ATTACHMENT_LOAD_OP_CLEAR)
            .storeOp(VK10.VK_ATTACHMENT_STORE_OP_DONT_CARE)
            .stencilLoadOp(VK10.VK_ATTACHMENT_LOAD_OP_DONT_CARE)
            .stencilStoreOp(VK10.VK_ATTACHMENT_STORE_OP_DONT_CARE)
            .initialLayout(VK10.VK_IMAGE_LAYOUT_UNDEFINED)
            .finalLayout(VK10.VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL)
        val colorReference = VkAttachmentReference.calloc(1, stack)
        colorReference[0].attachment(0).layout(VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
        val depthReference = if (sampled) VkAttachmentReference.calloc(stack)
            .attachment(1).layout(VK10.VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL) else null
        val subpasses = VkSubpassDescription.calloc(1, stack)
        subpasses[0].pipelineBindPoint(VK10.VK_PIPELINE_BIND_POINT_GRAPHICS)
            .colorAttachmentCount(1).pColorAttachments(colorReference)
        if (depthReference != null) subpasses[0].pDepthStencilAttachment(depthReference)
        val dependencies = VkSubpassDependency.calloc(if (sampled) 2 else 1, stack)
        val attachmentStages = VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT or
            VK10.VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT or VK10.VK_PIPELINE_STAGE_LATE_FRAGMENT_TESTS_BIT
        if (sampled) {
            // With frames in flight, the previous frame's GUI pass may still sample this image and its
            // depth pass may still write depth: wait for both before clearing them again.
            dependencies[0].srcSubpass(VK10.VK_SUBPASS_EXTERNAL).dstSubpass(0)
                .srcStageMask(attachmentStages or VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT)
                .dstStageMask(attachmentStages)
                .srcAccessMask(VK10.VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT)
                .dstAccessMask(VK10.VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT or
                    VK10.VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_READ_BIT or VK10.VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT)
            dependencies[1].srcSubpass(0).dstSubpass(VK10.VK_SUBPASS_EXTERNAL)
                .srcStageMask(VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT)
                .dstStageMask(VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT)
                .srcAccessMask(VK10.VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT)
                .dstAccessMask(VK10.VK_ACCESS_SHADER_READ_BIT)
        } else {
            dependencies[0].srcSubpass(VK10.VK_SUBPASS_EXTERNAL).dstSubpass(0)
                .srcStageMask(VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT)
                .dstStageMask(VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT)
                .srcAccessMask(0).dstAccessMask(VK10.VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT)
        }
        val info = VkRenderPassCreateInfo.calloc(stack)
            .sType(VK10.VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO)
            .pAttachments(attachments).pSubpasses(subpasses).pDependencies(dependencies)
        val output = stack.mallocLong(1)
        result(VK10.vkCreateRenderPass(device, info, null, output), "create render pass")
        return output[0]
    }

    private fun createSwapchainFramebuffer(imageView: Long, stack: MemoryStack): Long {
        val info = VkFramebufferCreateInfo.calloc(stack)
            .sType(VK10.VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO)
            .renderPass(renderPass)
            .pAttachments(stack.longs(imageView))
            .width(swapchainWidth).height(swapchainHeight).layers(1)
        val output = stack.mallocLong(1)
        result(VK10.vkCreateFramebuffer(device, info, null, output), "create framebuffer")
        return output[0]
    }

    private fun createPipeline(stack: MemoryStack) {
        val vertexShader = createShaderModule(VERTEX_SHADER, stack)
        val fragmentShader = try { createShaderModule(FRAGMENT_SHADER, stack) }
            catch (error: Throwable) { VK10.vkDestroyShaderModule(device, vertexShader, null); throw error }
        try {
            val name = stack.UTF8("main")
            val stages = VkPipelineShaderStageCreateInfo.calloc(2, stack)
            stages[0].sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO)
                .stage(VK10.VK_SHADER_STAGE_VERTEX_BIT).module(vertexShader).pName(name)
            stages[1].sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO)
                .stage(VK10.VK_SHADER_STAGE_FRAGMENT_BIT).module(fragmentShader).pName(name)
            val vertexInput = VkPipelineVertexInputStateCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO)
            val vertexBinding = VkVertexInputBindingDescription.calloc(1, stack)
            vertexBinding[0].binding(0).stride(FLOATS_PER_VERTEX * Float.SIZE_BYTES).inputRate(VK10.VK_VERTEX_INPUT_RATE_VERTEX)
            val vertexAttributes = VkVertexInputAttributeDescription.calloc(3, stack)
            vertexAttributes[0].location(0).binding(0).format(VK10.VK_FORMAT_R32G32B32_SFLOAT).offset(0)
            vertexAttributes[1].location(1).binding(0).format(VK10.VK_FORMAT_R32G32_SFLOAT).offset(UV_OFFSET_FLOATS * Float.SIZE_BYTES)
            vertexAttributes[2].location(2).binding(0).format(VK10.VK_FORMAT_R32G32B32_SFLOAT).offset(NORMAL_OFFSET_FLOATS * Float.SIZE_BYTES)
            vertexInput.pVertexBindingDescriptions(vertexBinding).pVertexAttributeDescriptions(vertexAttributes)
            val assembly = VkPipelineInputAssemblyStateCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO)
                .topology(VK10.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST)
            val viewport = VkPipelineViewportStateCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO)
                .viewportCount(1).scissorCount(1)
            val dynamic = VkPipelineDynamicStateCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_DYNAMIC_STATE_CREATE_INFO)
                .pDynamicStates(stack.ints(VK10.VK_DYNAMIC_STATE_VIEWPORT, VK10.VK_DYNAMIC_STATE_SCISSOR))
            val rasterization = VkPipelineRasterizationStateCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO)
                .polygonMode(VK10.VK_POLYGON_MODE_FILL)
                .cullMode(VK10.VK_CULL_MODE_NONE)
                .frontFace(VK10.VK_FRONT_FACE_COUNTER_CLOCKWISE)
                .lineWidth(1f)
            val multisample = VkPipelineMultisampleStateCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO)
                .rasterizationSamples(VK10.VK_SAMPLE_COUNT_1_BIT)
            val depthStencil = VkPipelineDepthStencilStateCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_DEPTH_STENCIL_STATE_CREATE_INFO)
                .depthTestEnable(true).depthWriteEnable(true)
                .depthCompareOp(VK10.VK_COMPARE_OP_LESS)
            val colorAttachment = VkPipelineColorBlendAttachmentState.calloc(1, stack)
            colorAttachment[0].colorWriteMask(VK10.VK_COLOR_COMPONENT_R_BIT or VK10.VK_COLOR_COMPONENT_G_BIT or VK10.VK_COLOR_COMPONENT_B_BIT or VK10.VK_COLOR_COMPONENT_A_BIT)
            val blending = VkPipelineColorBlendStateCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO)
                .pAttachments(colorAttachment)
            val pushConstants = VkPushConstantRange.calloc(1, stack)
            pushConstants[0].stageFlags(VK10.VK_SHADER_STAGE_VERTEX_BIT or VK10.VK_SHADER_STAGE_FRAGMENT_BIT)
                .offset(0).size(PUSH_CONSTANT_BYTES)
            val layoutInfo = VkPipelineLayoutCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO)
                .pSetLayouts(stack.longs(descriptorLayout))
                .pPushConstantRanges(pushConstants)
            val output = stack.mallocLong(1)
            result(VK10.vkCreatePipelineLayout(device, layoutInfo, null, output), "create pipeline layout")
            pipelineLayout = output[0]
            val info = VkGraphicsPipelineCreateInfo.calloc(1, stack)
            info[0].sType(VK10.VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO)
                .pStages(stages)
                .pVertexInputState(vertexInput)
                .pInputAssemblyState(assembly)
                .pViewportState(viewport)
                .pRasterizationState(rasterization)
                .pMultisampleState(multisample)
                .pDepthStencilState(depthStencil)
                .pColorBlendState(blending)
                .pDynamicState(dynamic)
                .layout(pipelineLayout)
                .renderPass(offscreenRenderPass)
                .subpass(0)
            result(VK10.vkCreateGraphicsPipelines(device, VK10.VK_NULL_HANDLE, info, null, output), "create graphics pipeline")
            pipeline = output[0]
        } finally {
            VK10.vkDestroyShaderModule(device, fragmentShader, null)
            VK10.vkDestroyShaderModule(device, vertexShader, null)
        }
    }

    private fun createShaderModule(path: String, stack: MemoryStack): Long {
        val bytes = checkNotNull(javaClass.getResourceAsStream(path)) { "Missing packaged Vulkan shader: $path" }.use { it.readBytes() }
        val code = stack.malloc(bytes.size)
        code.put(bytes).flip()
        val info = VkShaderModuleCreateInfo.calloc(stack)
            .sType(VK10.VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO)
            .pCode(code)
        val output = stack.mallocLong(1)
        result(VK10.vkCreateShaderModule(device, info, null, output), "create shader module $path")
        return output[0]
    }

    override fun close() {
        if (pipeline != VK10.VK_NULL_HANDLE) VK10.vkDestroyPipeline(device, pipeline, null)
        if (pipelineLayout != VK10.VK_NULL_HANDLE) VK10.vkDestroyPipelineLayout(device, pipelineLayout, null)
        descriptorPools.forEach { VK10.vkDestroyDescriptorPool(device, it, null) }
        descriptorPools.clear()
        poolUsage.clear()
        textureDescriptors.clear()
        if (descriptorLayout != VK10.VK_NULL_HANDLE) VK10.vkDestroyDescriptorSetLayout(device, descriptorLayout, null)
        destroySwapchainTargets()
        target?.close()
        target = null
        if (renderPass != VK10.VK_NULL_HANDLE) VK10.vkDestroyRenderPass(device, renderPass, null)
        if (offscreenRenderPass != VK10.VK_NULL_HANDLE) VK10.vkDestroyRenderPass(device, offscreenRenderPass, null)
        mesh?.close()
        mesh = null
        pipeline = VK10.VK_NULL_HANDLE
        pipelineLayout = VK10.VK_NULL_HANDLE
        descriptorLayout = VK10.VK_NULL_HANDLE
        renderPass = VK10.VK_NULL_HANDLE
        offscreenRenderPass = VK10.VK_NULL_HANDLE
    }

    private fun result(code: Int, operation: String) {
        check(code == VK10.VK_SUCCESS) { "Could not $operation (VkResult $code)." }
    }
}
