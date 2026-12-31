package io.github.guenzelsen.ktGameForge.graphics.vulkan

import imgui.ImDrawData
import imgui.ImGui
import imgui.flag.ImGuiBackendFlags
import imgui.flag.ImGuiConfigFlags
import imgui.glfw.ImGuiImplGlfw
import imgui.type.ImInt
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkBufferCreateInfo
import org.lwjgl.vulkan.VkCommandBuffer
import org.lwjgl.vulkan.VkDescriptorImageInfo
import org.lwjgl.vulkan.VkDescriptorPoolCreateInfo
import org.lwjgl.vulkan.VkDescriptorPoolSize
import org.lwjgl.vulkan.VkDescriptorSetAllocateInfo
import org.lwjgl.vulkan.VkDescriptorSetLayoutBinding
import org.lwjgl.vulkan.VkDescriptorSetLayoutCreateInfo
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkGraphicsPipelineCreateInfo
import org.lwjgl.vulkan.VkMemoryAllocateInfo
import org.lwjgl.vulkan.VkMemoryRequirements
import org.lwjgl.vulkan.VkPhysicalDevice
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties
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
import org.lwjgl.vulkan.VkQueue
import org.lwjgl.vulkan.VkRect2D
import org.lwjgl.vulkan.VkShaderModuleCreateInfo
import org.lwjgl.vulkan.VkSpecializationInfo
import org.lwjgl.vulkan.VkSpecializationMapEntry
import org.lwjgl.vulkan.VkVertexInputAttributeDescription
import org.lwjgl.vulkan.VkVertexInputBindingDescription
import org.lwjgl.vulkan.VkViewport
import org.lwjgl.vulkan.VkWriteDescriptorSet
import java.nio.ByteBuffer

/** Renders imgui-java draw data with Vulkan for the standalone prototype. */
internal class VulkanPrototypeImGui(
    private val device: VkDevice,
    private val physicalDevice: VkPhysicalDevice,
    queue: VkQueue,
    queueFamily: Int,
    window: Long,
    renderPass: Long,
    private var width: Int,
    private var height: Int,
    private val previewImageView: Long,
    private val previewSampler: Long,
    private val ownsContext: Boolean = true,
    /** Swapchain format; selects whether the shader or the hardware performs the sRGB encode. */
    outputFormat: Int = VulkanFormats.PREFERRED_PRESENT_FORMATS.first(),
    /** Number of frames that may be in flight; each gets its own host-visible draw buffers. */
    frameSlots: Int = 1,
) : AutoCloseable {
    private companion object {
        const val VERTEX_SHADER = "/shaders/vulkan/imgui.vert.spv"
        const val FRAGMENT_SHADER = "/shaders/vulkan/imgui.frag.spv"
        const val TRANSFORM_BYTES = 4 * Float.SIZE_BYTES
        const val MAX_IMAGE_REGISTRATIONS = 128
        const val MINIMUM_DRAW_BUFFER_BYTES = 4096
        const val OUTPUT_IS_SRGB_CONSTANT_ID = 0
    }

    private val outputIsSrgb = VulkanFormats.isSrgb(outputFormat)

    private val platform = ImGuiImplGlfw()
    private var fontTexture: VulkanPrototypeTexture? = null
    private var descriptorLayout = VK10.VK_NULL_HANDLE
    private var descriptorPool = VK10.VK_NULL_HANDLE
    private var fontDescriptor = VK10.VK_NULL_HANDLE
    private var previewDescriptor = VK10.VK_NULL_HANDLE
    private val imageDescriptors = mutableSetOf<Long>()
    private var pipelineLayout = VK10.VK_NULL_HANDLE
    private var pipeline = VK10.VK_NULL_HANDLE
    private val vertexBuffers = arrayOfNulls<HostBuffer>(frameSlots)
    private val indexBuffers = arrayOfNulls<HostBuffer>(frameSlots)
    var submittedCommands = 0
        private set

    init {
        if (ownsContext) ImGui.createContext()
        try {
            val io = ImGui.getIO()
            if (ownsContext) {
                io.setIniFilename(null)
                io.addConfigFlags(ImGuiConfigFlags.DockingEnable)
            }
            io.addBackendFlags(ImGuiBackendFlags.RendererHasVtxOffset)
            check(platform.init(window, true)) { "Could not initialize the ImGui GLFW platform backend." }
            val fontWidth = ImInt()
            val fontHeight = ImInt()
            val pixels = io.fonts.getTexDataAsRGBA32(fontWidth, fontHeight)
            fontTexture =
                VulkanPrototypeTexture(
                    device,
                    physicalDevice,
                    queue,
                    queueFamily,
                    fontWidth.get(),
                    fontHeight.get(),
                    pixels,
                    VK10.VK_FILTER_LINEAR,
                )
            MemoryStack.stackPush().use { stack ->
                createDescriptors(stack)
                createPipeline(renderPass, stack)
            }
            io.fonts.setTexID(fontDescriptor)
        } catch (error: Throwable) {
            close()
            throw error
        }
    }

    /** Builds a simple interactive panel for the current frame. */
    fun beginFrame(extraImage: Long? = null) {
        beginPlatformFrame()
        ImGui.newFrame()
        ImGui.dockSpaceOverViewport()
        ImGui.begin("Vulkan prototype")
        ImGui.text("Vulkan mesh, sampled texture, and depth")
        ImGui.text("WASD and Q/E move the camera")
        ImGui.image(previewDescriptor, 160f, 160f)
        if (extraImage != null) ImGui.image(extraImage, 64f, 64f)
        ImGui.end()
        ImGui.render()
    }

    /** Forwards GLFW input and updates ImGui display metrics before the editor builds widgets. */
    fun beginPlatformFrame() = platform.newFrame()

    /** Sets the presentation size without replacing the ImGui pipeline or input callbacks. */
    fun resize(
        width: Int,
        height: Int,
    ) {
        require(width > 0 && height > 0)
        this.width = width
        this.height = height
    }

    /** Updates the built-in viewport image after the offscreen target is recreated. */
    fun replacePreview(
        imageView: Long,
        sampler: Long,
    ) = MemoryStack.stackPush().use { stack ->
        result(VK10.vkDeviceWaitIdle(device), "wait before replacing ImGui viewport image")
        val imageInfo = VkDescriptorImageInfo.calloc(1, stack)
        imageInfo[0]
            .sampler(sampler)
            .imageView(imageView)
            .imageLayout(VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
        val write = VkWriteDescriptorSet.calloc(1, stack)
        write[0]
            .sType(VK10.VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET)
            .dstSet(previewDescriptor)
            .dstBinding(0)
            .descriptorType(VK10.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
            .descriptorCount(1)
            .pImageInfo(imageInfo)
        VK10.vkUpdateDescriptorSets(device, write, null)
    }

    val previewImageId: Long get() = previewDescriptor

    /** True when another [registerImage] call would exceed the descriptor pool. */
    val registrationsFull: Boolean get() = imageDescriptors.size >= MAX_IMAGE_REGISTRATIONS

    /**
     * Uploads draw lists into [frameSlot]'s buffers and records clipped indexed draws into an active render pass.
     *
     * The caller must have waited for the previous frame that used [frameSlot].
     */
    fun record(
        commandBuffer: VkCommandBuffer,
        stack: MemoryStack,
        frameSlot: Int = 0,
    ) {
        val drawData = ImGui.getDrawData()
        if (drawData.getCmdListsCount() == 0) return
        val vertexBytes = drawData.totalVtxCount * ImDrawData.sizeOfImDrawVert()
        val indexBytes = drawData.totalIdxCount * ImDrawData.sizeOfImDrawIdx()
        if (vertexBytes == 0 || indexBytes == 0) return
        val vertexBuffer =
            ensureBuffer(vertexBuffers[frameSlot], vertexBytes, VK10.VK_BUFFER_USAGE_VERTEX_BUFFER_BIT, stack)
                .also { vertexBuffers[frameSlot] = it }
        val indexBuffer =
            ensureBuffer(indexBuffers[frameSlot], indexBytes, VK10.VK_BUFFER_USAGE_INDEX_BUFFER_BIT, stack)
                .also { indexBuffers[frameSlot] = it }
        var vertexOffsetBytes = 0
        var indexOffsetBytes = 0
        for (listIndex in 0 until drawData.getCmdListsCount()) {
            val vertices = drawData.getCmdListVtxBufferData(listIndex)
            vertexBuffer.write(vertices, vertexOffsetBytes)
            vertexOffsetBytes += vertices.remaining()
            val indices = drawData.getCmdListIdxBufferData(listIndex)
            indexBuffer.write(indices, indexOffsetBytes)
            indexOffsetBytes += indices.remaining()
        }
        VK10.vkCmdBindPipeline(commandBuffer, VK10.VK_PIPELINE_BIND_POINT_GRAPHICS, pipeline)
        val viewport = VkViewport.calloc(1, stack)
        viewport[0]
            .x(0f)
            .y(0f)
            .width(width.toFloat())
            .height(height.toFloat())
            .minDepth(0f)
            .maxDepth(1f)
        VK10.vkCmdSetViewport(commandBuffer, 0, viewport)
        VK10.vkCmdBindVertexBuffers(commandBuffer, 0, stack.longs(vertexBuffer.handle), stack.longs(0))
        val indexType = if (ImDrawData.sizeOfImDrawIdx() == Short.SIZE_BYTES) VK10.VK_INDEX_TYPE_UINT16 else VK10.VK_INDEX_TYPE_UINT32
        VK10.vkCmdBindIndexBuffer(commandBuffer, indexBuffer.handle, 0, indexType)
        val displayPosX = drawData.displayPosX
        val displayPosY = drawData.displayPosY
        val displayWidth = drawData.displaySizeX
        val displayHeight = drawData.displaySizeY
        val transform = stack.malloc(TRANSFORM_BYTES)
        transform.asFloatBuffer().put(
            floatArrayOf(
                2f / displayWidth,
                2f / displayHeight,
                -1f - displayPosX * 2f / displayWidth,
                -1f - displayPosY * 2f / displayHeight,
            ),
        )
        VK10.vkCmdPushConstants(commandBuffer, pipelineLayout, VK10.VK_SHADER_STAGE_VERTEX_BIT, 0, transform)
        val scissor = VkRect2D.calloc(1, stack)
        var globalVertexOffset = 0
        var globalIndexOffset = 0
        for (listIndex in 0 until drawData.getCmdListsCount()) {
            for (commandIndex in 0 until drawData.getCmdListCmdBufferSize(listIndex)) {
                val count = drawData.getCmdListCmdBufferElemCount(listIndex, commandIndex)
                if (count == 0) continue
                val clip = drawData.getCmdListCmdBufferClipRect(listIndex, commandIndex)
                val scaleX = drawData.framebufferScaleX
                val scaleY = drawData.framebufferScaleY
                val x0 = ((clip.x - displayPosX) * scaleX).toInt().coerceIn(0, width)
                val y0 = ((clip.y - displayPosY) * scaleY).toInt().coerceIn(0, height)
                val x1 = ((clip.z - displayPosX) * scaleX).toInt().coerceIn(x0, width)
                val y1 = ((clip.w - displayPosY) * scaleY).toInt().coerceIn(y0, height)
                if (x1 == x0 || y1 == y0) continue
                scissor[0].offset().set(x0, y0)
                scissor[0].extent().set(x1 - x0, y1 - y0)
                VK10.vkCmdSetScissor(commandBuffer, 0, scissor)
                val descriptor = drawData.getCmdListCmdBufferTextureId(listIndex, commandIndex)
                check(descriptor in imageDescriptors) { "Unknown ImGui Vulkan image registration: $descriptor" }
                VK10.vkCmdBindDescriptorSets(
                    commandBuffer,
                    VK10.VK_PIPELINE_BIND_POINT_GRAPHICS,
                    pipelineLayout,
                    0,
                    stack.longs(descriptor),
                    null,
                )
                VK10.vkCmdDrawIndexed(
                    commandBuffer,
                    count,
                    1,
                    globalIndexOffset + drawData.getCmdListCmdBufferIdxOffset(listIndex, commandIndex),
                    globalVertexOffset + drawData.getCmdListCmdBufferVtxOffset(listIndex, commandIndex),
                    0,
                )
                submittedCommands++
            }
            globalVertexOffset += drawData.getCmdListVtxBufferSize(listIndex)
            globalIndexOffset += drawData.getCmdListIdxBufferSize(listIndex)
        }
    }

    private fun ensureBuffer(
        existing: HostBuffer?,
        needed: Int,
        usage: Int,
        stack: MemoryStack,
    ): HostBuffer {
        if (existing != null && existing.capacity >= needed) return existing
        existing?.close()
        return HostBuffer(needed.coerceAtLeast(MINIMUM_DRAW_BUFFER_BYTES), usage, stack)
    }

    private fun createDescriptors(stack: MemoryStack) {
        val binding = VkDescriptorSetLayoutBinding.calloc(1, stack)
        binding[0]
            .binding(0)
            .descriptorType(VK10.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
            .descriptorCount(1)
            .stageFlags(VK10.VK_SHADER_STAGE_FRAGMENT_BIT)
        val layoutInfo =
            VkDescriptorSetLayoutCreateInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO)
                .pBindings(binding)
        val output = stack.mallocLong(1)
        result(VK10.vkCreateDescriptorSetLayout(device, layoutInfo, null, output), "create ImGui descriptor layout")
        descriptorLayout = output[0]
        val poolSizes = VkDescriptorPoolSize.calloc(1, stack)
        poolSizes[0].type(VK10.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER).descriptorCount(MAX_IMAGE_REGISTRATIONS)
        val poolInfo =
            VkDescriptorPoolCreateInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO)
                .flags(VK10.VK_DESCRIPTOR_POOL_CREATE_FREE_DESCRIPTOR_SET_BIT)
                .maxSets(MAX_IMAGE_REGISTRATIONS)
                .pPoolSizes(poolSizes)
        result(VK10.vkCreateDescriptorPool(device, poolInfo, null, output), "create ImGui descriptor pool")
        descriptorPool = output[0]
        val allocation =
            VkDescriptorSetAllocateInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO)
                .descriptorPool(descriptorPool)
                .pSetLayouts(stack.longs(descriptorLayout, descriptorLayout))
        val descriptorOutput = stack.mallocLong(2)
        result(VK10.vkAllocateDescriptorSets(device, allocation, descriptorOutput), "allocate ImGui image registrations")
        fontDescriptor = descriptorOutput[0]
        previewDescriptor = descriptorOutput[1]
        imageDescriptors.add(fontDescriptor)
        imageDescriptors.add(previewDescriptor)
        val images = VkDescriptorImageInfo.calloc(2, stack)
        images[0]
            .sampler(checkNotNull(fontTexture).sampler)
            .imageView(checkNotNull(fontTexture).imageView)
            .imageLayout(VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
        images[1]
            .sampler(previewSampler)
            .imageView(previewImageView)
            .imageLayout(VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
        val writes = VkWriteDescriptorSet.calloc(2, stack)
        for (index in 0..1) {
            writes[index]
                .sType(VK10.VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET)
                .dstSet(descriptorOutput[index])
                .dstBinding(0)
                .descriptorType(VK10.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                .descriptorCount(1)
                .pImageInfo(images.slice(index, 1))
        }
        VK10.vkUpdateDescriptorSets(device, writes, null)
    }

    /** Registers a sampled image for ImGui drawing; retire it before releasing the image or sampler. */
    fun registerImage(
        imageView: Long,
        sampler: Long,
    ): Long =
        MemoryStack.stackPush().use { stack ->
            check(imageDescriptors.size < MAX_IMAGE_REGISTRATIONS) { "Vulkan ImGui image registration capacity exceeded." }
            val allocation =
                VkDescriptorSetAllocateInfo
                    .calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO)
                    .descriptorPool(descriptorPool)
                    .pSetLayouts(stack.longs(descriptorLayout))
            val output = stack.mallocLong(1)
            result(VK10.vkAllocateDescriptorSets(device, allocation, output), "register ImGui sampled image")
            val imageInfo = VkDescriptorImageInfo.calloc(1, stack)
            imageInfo[0]
                .sampler(sampler)
                .imageView(imageView)
                .imageLayout(VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
            val write = VkWriteDescriptorSet.calloc(1, stack)
            write[0]
                .sType(VK10.VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET)
                .dstSet(output[0])
                .dstBinding(0)
                .descriptorType(VK10.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                .descriptorCount(1)
                .pImageInfo(imageInfo)
            VK10.vkUpdateDescriptorSets(device, write, null)
            imageDescriptors.add(output[0])
            output[0]
        }

    /** Waits for submitted GUI work, then releases a dynamic image registration. */
    fun retireImage(descriptor: Long) {
        require(descriptor != fontDescriptor && descriptor != previewDescriptor) { "Built-in ImGui images belong to the renderer." }
        if (descriptor !in imageDescriptors) return
        result(VK10.vkDeviceWaitIdle(device), "wait before retiring ImGui image")
        releaseImage(descriptor)
    }

    /** Releases a dynamic image registration immediately; no submitted frame may still reference it. */
    fun releaseImage(descriptor: Long) {
        require(descriptor != fontDescriptor && descriptor != previewDescriptor) { "Built-in ImGui images belong to the renderer." }
        if (!imageDescriptors.remove(descriptor)) return
        MemoryStack.stackPush().use { stack ->
            result(VK10.vkFreeDescriptorSets(device, descriptorPool, stack.longs(descriptor)), "retire ImGui image")
        }
    }

    private fun createPipeline(
        renderPass: Long,
        stack: MemoryStack,
    ) {
        val vertexShader = createShaderModule(VERTEX_SHADER, stack)
        val fragmentShader =
            try {
                createShaderModule(FRAGMENT_SHADER, stack)
            } catch (
                error: Throwable,
            ) {
                VK10.vkDestroyShaderModule(device, vertexShader, null)
                throw error
            }
        try {
            val name = stack.UTF8("main")
            val stages = VkPipelineShaderStageCreateInfo.calloc(2, stack)
            stages[0]
                .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO)
                .stage(VK10.VK_SHADER_STAGE_VERTEX_BIT)
                .module(vertexShader)
                .pName(name)
            stages[1]
                .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO)
                .stage(VK10.VK_SHADER_STAGE_FRAGMENT_BIT)
                .module(fragmentShader)
                .pName(name)
                .pSpecializationInfo(
                    VkSpecializationInfo
                        .calloc(stack)
                        .pMapEntries(
                            VkSpecializationMapEntry.calloc(1, stack).also { entries ->
                                entries[0].constantID(OUTPUT_IS_SRGB_CONSTANT_ID).offset(0).size(Int.SIZE_BYTES.toLong())
                            },
                        ).pData(stack.malloc(Int.SIZE_BYTES).putInt(0, if (outputIsSrgb) VK10.VK_TRUE else VK10.VK_FALSE)),
                )
            val binding = VkVertexInputBindingDescription.calloc(1, stack)
            binding[0].binding(0).stride(ImDrawData.sizeOfImDrawVert()).inputRate(VK10.VK_VERTEX_INPUT_RATE_VERTEX)
            val attributes = VkVertexInputAttributeDescription.calloc(3, stack)
            attributes[0]
                .location(0)
                .binding(0)
                .format(VK10.VK_FORMAT_R32G32_SFLOAT)
                .offset(0)
            attributes[1]
                .location(1)
                .binding(0)
                .format(VK10.VK_FORMAT_R32G32_SFLOAT)
                .offset(2 * Float.SIZE_BYTES)
            attributes[2]
                .location(2)
                .binding(0)
                .format(VK10.VK_FORMAT_R8G8B8A8_UNORM)
                .offset(4 * Float.SIZE_BYTES)
            val vertexInput =
                VkPipelineVertexInputStateCreateInfo
                    .calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO)
                    .pVertexBindingDescriptions(binding)
                    .pVertexAttributeDescriptions(attributes)
            val assembly =
                VkPipelineInputAssemblyStateCreateInfo
                    .calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO)
                    .topology(VK10.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST)
            val viewports = VkViewport.calloc(1, stack)
            viewports[0]
                .x(0f)
                .y(0f)
                .width(width.toFloat())
                .height(height.toFloat())
                .minDepth(0f)
                .maxDepth(1f)
            val scissors = VkRect2D.calloc(1, stack)
            scissors[0].offset().set(0, 0)
            scissors[0].extent().set(width, height)
            val viewport =
                VkPipelineViewportStateCreateInfo
                    .calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO)
                    .pViewports(viewports)
                    .pScissors(scissors)
            val rasterization =
                VkPipelineRasterizationStateCreateInfo
                    .calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO)
                    .polygonMode(VK10.VK_POLYGON_MODE_FILL)
                    .cullMode(VK10.VK_CULL_MODE_NONE)
                    .frontFace(VK10.VK_FRONT_FACE_COUNTER_CLOCKWISE)
                    .lineWidth(1f)
            val multisample =
                VkPipelineMultisampleStateCreateInfo
                    .calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO)
                    .rasterizationSamples(VK10.VK_SAMPLE_COUNT_1_BIT)
            val depthStencil =
                VkPipelineDepthStencilStateCreateInfo
                    .calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_DEPTH_STENCIL_STATE_CREATE_INFO)
                    .depthTestEnable(false)
                    .depthWriteEnable(false)
                    .depthCompareOp(VK10.VK_COMPARE_OP_ALWAYS)
            val colorAttachment = VkPipelineColorBlendAttachmentState.calloc(1, stack)
            colorAttachment[0]
                .blendEnable(true)
                .srcColorBlendFactor(VK10.VK_BLEND_FACTOR_SRC_ALPHA)
                .dstColorBlendFactor(VK10.VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA)
                .colorBlendOp(VK10.VK_BLEND_OP_ADD)
                .srcAlphaBlendFactor(VK10.VK_BLEND_FACTOR_ONE)
                .dstAlphaBlendFactor(VK10.VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA)
                .alphaBlendOp(VK10.VK_BLEND_OP_ADD)
                .colorWriteMask(
                    VK10.VK_COLOR_COMPONENT_R_BIT or VK10.VK_COLOR_COMPONENT_G_BIT or VK10.VK_COLOR_COMPONENT_B_BIT or
                        VK10.VK_COLOR_COMPONENT_A_BIT,
                )
            val blending =
                VkPipelineColorBlendStateCreateInfo
                    .calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO)
                    .pAttachments(colorAttachment)
            val dynamic =
                VkPipelineDynamicStateCreateInfo
                    .calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_DYNAMIC_STATE_CREATE_INFO)
                    .pDynamicStates(stack.ints(VK10.VK_DYNAMIC_STATE_SCISSOR, VK10.VK_DYNAMIC_STATE_VIEWPORT))
            val push = VkPushConstantRange.calloc(1, stack)
            push[0].stageFlags(VK10.VK_SHADER_STAGE_VERTEX_BIT).offset(0).size(TRANSFORM_BYTES)
            val layout =
                VkPipelineLayoutCreateInfo
                    .calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO)
                    .pSetLayouts(stack.longs(descriptorLayout))
                    .pPushConstantRanges(push)
            val output = stack.mallocLong(1)
            result(VK10.vkCreatePipelineLayout(device, layout, null, output), "create ImGui pipeline layout")
            pipelineLayout = output[0]
            val info = VkGraphicsPipelineCreateInfo.calloc(1, stack)
            info[0]
                .sType(VK10.VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO)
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
                .renderPass(renderPass)
                .subpass(0)
            result(VK10.vkCreateGraphicsPipelines(device, VK10.VK_NULL_HANDLE, info, null, output), "create ImGui graphics pipeline")
            pipeline = output[0]
        } finally {
            VK10.vkDestroyShaderModule(device, fragmentShader, null)
            VK10.vkDestroyShaderModule(device, vertexShader, null)
        }
    }

    private fun createShaderModule(
        path: String,
        stack: MemoryStack,
    ): Long {
        val bytes = checkNotNull(javaClass.getResourceAsStream(path)) { "Missing packaged Vulkan shader: $path" }.use { it.readBytes() }
        val code = stack.malloc(bytes.size)
        code.put(bytes).flip()
        val info =
            VkShaderModuleCreateInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO)
                .pCode(code)
        val output = stack.mallocLong(1)
        result(VK10.vkCreateShaderModule(device, info, null, output), "create ImGui shader module $path")
        return output[0]
    }

    override fun close() {
        vertexBuffers.forEach { it?.close() }
        indexBuffers.forEach { it?.close() }
        if (pipeline != VK10.VK_NULL_HANDLE) VK10.vkDestroyPipeline(device, pipeline, null)
        if (pipelineLayout != VK10.VK_NULL_HANDLE) VK10.vkDestroyPipelineLayout(device, pipelineLayout, null)
        if (descriptorPool != VK10.VK_NULL_HANDLE) VK10.vkDestroyDescriptorPool(device, descriptorPool, null)
        if (descriptorLayout != VK10.VK_NULL_HANDLE) VK10.vkDestroyDescriptorSetLayout(device, descriptorLayout, null)
        fontTexture?.close()
        val _ = runCatching { platform.shutdown() }
        if (ownsContext) ImGui.destroyContext()
    }

    private inner class HostBuffer(
        val capacity: Int,
        usage: Int,
        stack: MemoryStack,
    ) : AutoCloseable {
        var handle = VK10.VK_NULL_HANDLE
            private set
        private var memory = VK10.VK_NULL_HANDLE
        private var mapped = 0L

        init {
            try {
                val info =
                    VkBufferCreateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO)
                        .size(capacity.toLong())
                        .usage(usage)
                        .sharingMode(VK10.VK_SHARING_MODE_EXCLUSIVE)
                val output = stack.mallocLong(1)
                result(VK10.vkCreateBuffer(device, info, null, output), "create ImGui draw buffer")
                handle = output[0]
                val requirements = VkMemoryRequirements.calloc(stack)
                VK10.vkGetBufferMemoryRequirements(device, handle, requirements)
                val properties = VkPhysicalDeviceMemoryProperties.calloc(stack)
                VK10.vkGetPhysicalDeviceMemoryProperties(physicalDevice, properties)
                val flags = VK10.VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT or VK10.VK_MEMORY_PROPERTY_HOST_COHERENT_BIT
                val memoryType =
                    (0 until properties.memoryTypeCount()).firstOrNull { index ->
                        requirements.memoryTypeBits() and (1 shl index) != 0 &&
                            properties.memoryTypes(index).propertyFlags() and flags == flags
                    } ?: error("No host-visible Vulkan memory is available for ImGui draw data.")
                val allocation =
                    VkMemoryAllocateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO)
                        .allocationSize(requirements.size())
                        .memoryTypeIndex(memoryType)
                result(VK10.vkAllocateMemory(device, allocation, null, output), "allocate ImGui draw memory")
                memory = output[0]
                result(VK10.vkBindBufferMemory(device, handle, memory, 0), "bind ImGui draw memory")
                val pointer = stack.mallocPointer(1)
                result(VK10.vkMapMemory(device, memory, 0, capacity.toLong(), 0, pointer), "map ImGui draw buffer")
                mapped = pointer[0]
            } catch (error: Throwable) {
                close()
                throw error
            }
        }

        fun write(
            source: ByteBuffer,
            offset: Int,
        ) {
            check(offset + source.remaining() <= capacity) { "ImGui draw data exceeds allocated buffer" }
            MemoryUtil.memCopy(MemoryUtil.memAddress(source), mapped + offset, source.remaining().toLong())
        }

        override fun close() {
            if (mapped != 0L) VK10.vkUnmapMemory(device, memory)
            if (handle != VK10.VK_NULL_HANDLE) VK10.vkDestroyBuffer(device, handle, null)
            if (memory != VK10.VK_NULL_HANDLE) VK10.vkFreeMemory(device, memory, null)
            mapped = 0L
            handle = VK10.VK_NULL_HANDLE
            memory = VK10.VK_NULL_HANDLE
        }
    }

    private fun result(
        code: Int,
        operation: String,
    ) {
        check(code == VK10.VK_SUCCESS) { "Could not $operation (VkResult $code)." }
    }
}
