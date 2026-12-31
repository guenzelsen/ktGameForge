package io.github.guenzelsen.ktGameForge.graphics.vulkan

import io.github.guenzelsen.ktGameForge.data.Data
import io.github.guenzelsen.ktGameForge.graphics.SceneLighting
import io.github.guenzelsen.ktGameForge.graphics.resource.AlphaMode
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshData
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
import org.lwjgl.vulkan.VkPhysicalDeviceProperties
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
import org.lwjgl.vulkan.VkQueryPoolCreateInfo
import org.lwjgl.vulkan.VkQueueFamilyProperties
import org.lwjgl.vulkan.VkRect2D
import org.lwjgl.vulkan.VkRenderPassBeginInfo
import org.lwjgl.vulkan.VkRenderPassCreateInfo
import org.lwjgl.vulkan.VkShaderModuleCreateInfo
import org.lwjgl.vulkan.VkStencilOpState
import org.lwjgl.vulkan.VkSubpassDependency
import org.lwjgl.vulkan.VkSubpassDescription
import org.lwjgl.vulkan.VkVertexInputAttributeDescription
import org.lwjgl.vulkan.VkVertexInputBindingDescription
import org.lwjgl.vulkan.VkViewport
import org.lwjgl.vulkan.VkWriteDescriptorSet
import java.nio.ByteBuffer
import java.util.IdentityHashMap

/**
 * Owns the Vulkan scene renderer: render passes, pipelines, descriptors, the offscreen viewport target, the
 * shadow map, and the swapchain framebuffers used by the GUI pass.
 *
 * Each frame records, in one command buffer: the directional shadow pass, the offscreen scene pass (skybox,
 * lit meshes, selection outline), and the swapchain pass for the GUI. Viewport and swapchain sizes change
 * independently: [resizeViewport] replaces only the offscreen target and [replaceSwapchain] replaces only
 * swapchain views and framebuffers, so shaders, pipelines, and texture descriptors survive both.
 */
internal class VulkanScenePipeline(
    private val device: VkDevice,
    private val physicalDevice: VkPhysicalDevice,
    queueFamily: Int,
    swapchain: Long,
    private val format: Int,
    width: Int,
    height: Int,
    /** Bound for meshes without a texture; white, so the material tint is shown unchanged. */
    private val fallbackTexture: VulkanPrototypeTexture,
    private var swapchainWidth: Int = width,
    private var swapchainHeight: Int = height,
    /** Number of command buffers that may be in flight; each gets its own frame uniforms and timestamps. */
    private val frameSlots: Int = 1,
    /** Format of the sampled offscreen scene image, independent of the swapchain format. */
    val sceneFormat: Int = VulkanFormats.SCENE_FORMAT,
) : AutoCloseable {
    companion object {
        /** Packaged SPIR-V of the scene shaders; their GLSL sources sit next to them. */
        const val SCENE_VERTEX_SHADER = "/shaders/vulkan/scene.vert.spv"
        const val SCENE_FRAGMENT_SHADER = "/shaders/vulkan/scene.frag.spv"
        private const val SHADOW_VERTEX_SHADER = "/shaders/vulkan/shadow.vert.spv"
        private const val MASK_SHADOW_VERTEX_SHADER = "/shaders/vulkan/shadow_mask.vert.spv"
        private const val MASK_SHADOW_FRAGMENT_SHADER = "/shaders/vulkan/shadow_mask.frag.spv"

        /** Sample counts the engine offers; a count's value equals its Vulkan flag bit. */
        private val OFFERED_SAMPLE_COUNTS = listOf(2, 4)
        private const val SKYBOX_VERTEX_SHADER = "/shaders/vulkan/skybox.vert.spv"
        private const val SKYBOX_FRAGMENT_SHADER = "/shaders/vulkan/skybox.frag.spv"
        private const val OUTLINE_VERTEX_SHADER = "/shaders/vulkan/outline.vert.spv"
        private const val OUTLINE_FRAGMENT_SHADER = "/shaders/vulkan/outline.frag.spv"
        private const val SHADER_ENTRY_POINT = "main"

        /** Push constants: model matrix, then two vec4 values (tint and material, or outline offset and color). */
        private const val PUSH_CONSTANT_BYTES = 24 * Float.SIZE_BYTES
        private const val MATRIX_FLOATS = 16
        private const val FLOATS_PER_VERTEX = 8
        private const val POSITION_ONLY = 1
        private const val POSITION_AND_UV = 2
        private const val ALL_ATTRIBUTES = 3
        private const val UV_OFFSET_FLOATS = 3
        private const val NORMAL_OFFSET_FLOATS = 5

        /** Descriptor sets per pool; a full pool is followed by a new one instead of failing. */
        private const val TEXTURES_PER_POOL = 64
        private const val FRAME_SET = 0
        private const val MATERIAL_SET = 1
        private const val NORMAL_SET = 2

        /** Shadow map size used until a scene enables shadows. */
        private const val PLACEHOLDER_SHADOW_RESOLUTION = 1

        /** OpenGL clears to sRGB 0.1 grey on a UNORM target; the same bytes on an sRGB target need linear values. */
        private val CLEAR_COLOR = SceneLighting.linear(0.1f)
        private const val OUTLINE_STENCIL_REFERENCE = 1
        private const val STENCIL_MASK = 0xff

        /** Outline thickness in clip-space units per viewport pixel, matching the OpenGL renderer. */
        private const val OUTLINE_PIXELS = 4f

        /** sRGB outline color of the OpenGL renderer; decoded because this target encodes on write. */
        private val OUTLINE_COLOR = floatArrayOf(1f, 0.65f, 0.1f).map(SceneLighting::linear)
        private const val TIMESTAMPS_PER_FRAME = 2
        private const val NANOSECONDS_PER_MILLISECOND = 1_000_000.0
        private const val ALL_COLOR_COMPONENTS =
            VK10.VK_COLOR_COMPONENT_R_BIT or VK10.VK_COLOR_COMPONENT_G_BIT or
                VK10.VK_COLOR_COMPONENT_B_BIT or VK10.VK_COLOR_COMPONENT_A_BIT
        private const val PUSH_STAGES = VK10.VK_SHADER_STAGE_VERTEX_BIT or VK10.VK_SHADER_STAGE_FRAGMENT_BIT
    }

    /** Which attachments a render pass owns. */
    private enum class PassKind { SWAPCHAIN, SCENE, SHADOW }

    /** Fixed-function choices that distinguish the scene, shadow, skybox, and outline pipelines. */
    private data class PipelineSpec(
        val vertexShader: ByteBuffer,
        val fragmentShader: ByteBuffer?,
        val renderPass: Long,
        /** Vertex attributes the shader reads, in the order position, UV, normal. */
        val attributes: Int = ALL_ATTRIBUTES,
        val depthTest: Boolean = true,
        val depthWrite: Boolean = true,
        val depthCompare: Int = VK10.VK_COMPARE_OP_LESS,
        val stencilCompare: Int? = null,
        val stencilWrite: Boolean = false,
        val colorWrite: Boolean = true,
        val blend: Boolean = false,
        val samples: Int = VK10.VK_SAMPLE_COUNT_1_BIT,
    )

    private var renderPass = VK10.VK_NULL_HANDLE
    private var offscreenRenderPass = VK10.VK_NULL_HANDLE
    private var shadowRenderPass = VK10.VK_NULL_HANDLE
    private var pipelineLayout = VK10.VK_NULL_HANDLE
    private var scenePipeline = VK10.VK_NULL_HANDLE
    private var blendPipeline = VK10.VK_NULL_HANDLE
    private var shadowPipeline = VK10.VK_NULL_HANDLE
    private var maskShadowPipeline = VK10.VK_NULL_HANDLE
    private var skyboxPipeline = VK10.VK_NULL_HANDLE
    private var outlineMaskPipeline = VK10.VK_NULL_HANDLE
    private var outlinePipeline = VK10.VK_NULL_HANDLE
    private var textureLayout = VK10.VK_NULL_HANDLE
    private var frameUniforms: VulkanFrameUniforms? = null
    private val descriptorPools = mutableListOf<Long>()
    private val poolUsage = mutableMapOf<Long, Int>()
    private var fallbackSet = VK10.VK_NULL_HANDLE
    private val textureDescriptors = IdentityHashMap<VulkanPrototypeTexture, TextureDescriptor>()
    private val normalDescriptors = IdentityHashMap<VulkanPrototypeTexture, TextureDescriptor>()
    private val skyboxDescriptors = IdentityHashMap<VulkanSkybox, TextureDescriptor>()
    private var mesh: VulkanPrototypeMesh? = null
    private var skyboxCube: VulkanPrototypeMesh? = null
    private var target: VulkanViewportTarget? = null
    private var shadowMap: VulkanShadowMap? = null
    private var imageViews = LongArray(0)
    private var swapchainImages = LongArray(0)
    private var framebuffers = LongArray(0)
    private var timestampPool = VK10.VK_NULL_HANDLE
    private var timestampPeriod = 0f
    private val timestampsWritten = BooleanArray(frameSlots)

    /** The scene shaders in use, kept to rebuild their pipelines when the sample count changes. */
    private var sceneShaders = packaged(SCENE_VERTEX_SHADER) to packaged(SCENE_FRAGMENT_SHADER)

    /** Samples per pixel of the scene pass. */
    var sampleCount = 1
        private set

    /** Sample counts usable for both the colour and depth-stencil attachments. */
    val supportedSampleCounts: List<Int> =
        MemoryStack.stackPush().use { stack ->
            val properties = VkPhysicalDeviceProperties.calloc(stack)
            VK10.vkGetPhysicalDeviceProperties(physicalDevice, properties)
            val limits = properties.limits()
            val supported =
                limits.framebufferColorSampleCounts() and limits.framebufferDepthSampleCounts() and
                    limits.framebufferStencilSampleCounts()
            listOf(1) + OFFERED_SAMPLE_COUNTS.filter { supported and it != 0 }
        }

    private data class TextureDescriptor(
        val pool: Long,
        val set: Long,
    )

    /** Depth-stencil format of the offscreen target; its stencil drives the selection outline. */
    val depthFormat = VulkanFormats.chooseDepthStencil { VulkanDepthImage.supportsAttachment(physicalDevice, it) }
    val renderPassHandle: Long get() = renderPass
    val previewImageView: Long get() = checkNotNull(target).imageView
    val previewSampler: Long get() = checkNotNull(target).sampler
    val previewImage: Long get() = checkNotNull(target).image
    val viewportWidth: Int get() = checkNotNull(target).width
    val viewportHeight: Int get() = checkNotNull(target).height
    val prototypeMesh: VulkanPrototypeMesh get() = checkNotNull(mesh)

    /** GPU time of the shadow and scene passes from the most recently completed frame, or null if unmeasured. */
    var gpuMilliseconds: Double? = null
        private set

    init {
        try {
            MemoryStack.stackPush().use { stack ->
                mesh = VulkanPrototypeMesh(device, physicalDevice)
                skyboxCube =
                    VulkanPrototypeMesh(
                        device,
                        physicalDevice,
                        MeshData(Data.vertices, Data.textCoords, Data.normals, Data.indices),
                    )
                renderPass = createRenderPass(stack, PassKind.SWAPCHAIN)
                offscreenRenderPass = createRenderPass(stack, PassKind.SCENE)
                shadowRenderPass = createRenderPass(stack, PassKind.SHADOW)
                target = createTarget(width, height)
                shadowMap = VulkanShadowMap(device, physicalDevice, shadowRenderPass, PLACEHOLDER_SHADOW_RESOLUTION)
                createSwapchainTargets(swapchain, stack)
                frameUniforms = VulkanFrameUniforms(device, physicalDevice, frameSlots)
                createDescriptors(stack)
                createPipelineLayout(stack)
                createPipelines()
                createTimestamps(queueFamily, stack)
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
    fun resizeViewport(
        width: Int,
        height: Int,
    ): VulkanViewportTarget {
        val replacement = createTarget(width, height)
        val previous = checkNotNull(target)
        target = replacement
        return previous
    }

    /**
     * Replaces the shadow map when [resolution] differs from the current one and returns the previous map.
     *
     * The caller must close the returned map only after frames that sampled it have completed.
     */
    fun ensureShadowResolution(resolution: Int): VulkanShadowMap? {
        val current = checkNotNull(shadowMap)
        if (current.resolution == resolution) return null
        shadowMap = VulkanShadowMap(device, physicalDevice, shadowRenderPass, resolution)
        checkNotNull(frameUniforms).invalidateShadowBindings()
        return current
    }

    /** Replaces swapchain image views and framebuffers; the caller must have waited for the device to idle. */
    fun replaceSwapchain(
        swapchain: Long,
        width: Int,
        height: Int,
    ) {
        destroySwapchainTargets()
        swapchainWidth = width
        swapchainHeight = height
        MemoryStack.stackPush().use { stack -> createSwapchainTargets(swapchain, stack) }
    }

    /**
     * Rebuilds the scene pass, its pipelines, and the offscreen target for [count] samples, one of
     * [supportedSampleCounts]. The caller must have waited for the device to idle and released retired targets.
     * The previous target's image view is destroyed. On failure the previous sample count stays in use.
     */
    fun setSampleCount(count: Int) {
        require(count in supportedSampleCounts) { "Unsupported sample count $count." }
        if (count == sampleCount) return
        val width = viewportWidth
        val height = viewportHeight
        val previous = detachScenePass()
        try {
            createScenePass(count, width, height)
        } catch (error: Throwable) {
            sampleCount = previous.sampleCount
            offscreenRenderPass = previous.renderPass
            target = previous.target
            scenePipeline = previous.scene
            blendPipeline = previous.blend
            skyboxPipeline = previous.skybox
            outlineMaskPipeline = previous.outlineMask
            outlinePipeline = previous.outline
            throw error
        }
        destroyScenePass(previous)
    }

    /**
     * Like [setSampleCount], but frees the previous pass first, for when memory cannot hold two targets. After a failure
     * there is no scene pass until another call succeeds.
     */
    fun recreateScenePass(
        count: Int,
        width: Int,
        height: Int,
    ) {
        require(count in supportedSampleCounts) { "Unsupported sample count $count." }
        destroyScenePass(detachScenePass())
        createScenePass(count, width, height)
    }

    /** Creates the detached scene pass anew; on failure nothing of it remains. */
    private fun createScenePass(
        count: Int,
        width: Int,
        height: Int,
    ) {
        try {
            sampleCount = count
            MemoryStack.stackPush().use { stack -> offscreenRenderPass = createRenderPass(stack, PassKind.SCENE) }
            target = createTarget(width, height)
            createScenePipelines()
        } catch (error: Throwable) {
            destroyScenePass(detachScenePass())
            throw error
        }
    }

    /** Everything that depends on the sample count. */
    private class ScenePass(
        val sampleCount: Int,
        val renderPass: Long,
        val target: VulkanViewportTarget?,
        val scene: Long,
        val blend: Long,
        val skybox: Long,
        val outlineMask: Long,
        val outline: Long,
    )

    /** Takes the current scene pass out of use without destroying it. */
    private fun detachScenePass(): ScenePass {
        val pass =
            ScenePass(
                sampleCount,
                offscreenRenderPass,
                target,
                scenePipeline,
                blendPipeline,
                skyboxPipeline,
                outlineMaskPipeline,
                outlinePipeline,
            )
        offscreenRenderPass = VK10.VK_NULL_HANDLE
        target = null
        scenePipeline = VK10.VK_NULL_HANDLE
        blendPipeline = VK10.VK_NULL_HANDLE
        skyboxPipeline = VK10.VK_NULL_HANDLE
        outlineMaskPipeline = VK10.VK_NULL_HANDLE
        outlinePipeline = VK10.VK_NULL_HANDLE
        return pass
    }

    private fun destroyScenePass(pass: ScenePass) {
        listOf(pass.scene, pass.blend, pass.skybox, pass.outlineMask, pass.outline)
            .filter { it != VK10.VK_NULL_HANDLE }
            .forEach { VK10.vkDestroyPipeline(device, it, null) }
        pass.target?.close()
        if (pass.renderPass != VK10.VK_NULL_HANDLE) VK10.vkDestroyRenderPass(device, pass.renderPass, null)
    }

    /**
     * Builds the scene pipelines from SPIR-V and installs them, returning the previous pipeline handles.
     *
     * The shaders must declare the `Frame` block, shadow sampler, material sampler, and push constants of
     * `scene.vert`/`scene.frag`. The caller destroys the returned handles after frames using them complete.
     */
    fun replaceSceneShaders(
        vertex: ByteBuffer,
        fragment: ByteBuffer,
    ): List<Long> {
        val solid = createPipeline(sceneSpec(vertex, fragment))
        val blended =
            try {
                createPipeline(sceneSpec(vertex, fragment).copy(depthWrite = false, blend = true))
            } catch (error: Throwable) {
                VK10.vkDestroyPipeline(device, solid, null)
                throw error
            }
        val previous = listOf(scenePipeline, blendPipeline)
        scenePipeline = solid
        blendPipeline = blended
        sceneShaders = vertex to fragment
        return previous
    }

    /** Destroys a pipeline returned by [replaceSceneShaders]. */
    fun destroyPipeline(pipeline: Long) = VK10.vkDestroyPipeline(device, pipeline, null)

    private fun createTarget(
        width: Int,
        height: Int,
    ) = VulkanViewportTarget(device, physicalDevice, offscreenRenderPass, sceneFormat, depthFormat, width, height, sampleCount)

    private fun sceneSpec(
        vertex: ByteBuffer,
        fragment: ByteBuffer,
    ) = PipelineSpec(vertex, fragment, offscreenRenderPass, samples = sampleCount)

    /** Records the shadow and scene passes into the offscreen target, then the swapchain pass for [drawOverlay]. */
    fun record(
        commandBuffer: VkCommandBuffer,
        imageIndex: Int,
        slot: Int,
        frame: VulkanSceneFrame,
        stack: MemoryStack,
        drawOverlay: ((VkCommandBuffer, MemoryStack) -> Unit)? = null,
        afterRender: ((VkCommandBuffer, Long, MemoryStack) -> Unit)? = null,
    ) {
        readTimestamps(slot, stack)
        val viewportTarget = checkNotNull(target)
        val shadow = checkNotNull(shadowMap)
        val frameSet = checkNotNull(frameUniforms).update(slot, frame, shadow.imageView, shadow.sampler)
        val begin =
            VkCommandBufferBeginInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO)
        result(VK10.vkBeginCommandBuffer(commandBuffer, begin), "begin scene command buffer")
        val firstQuery = slot * TIMESTAMPS_PER_FRAME
        if (timestampPool != VK10.VK_NULL_HANDLE) {
            VK10.vkCmdResetQueryPool(commandBuffer, timestampPool, firstQuery, TIMESTAMPS_PER_FRAME)
            VK10.vkCmdWriteTimestamp(commandBuffer, VK10.VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, timestampPool, firstQuery)
        }
        val push = stack.malloc(PUSH_CONSTANT_BYTES)
        recordShadowPass(commandBuffer, frame, frameSet, shadow, push, stack)
        recordScenePass(commandBuffer, frame, frameSet, viewportTarget, push, stack)
        if (timestampPool != VK10.VK_NULL_HANDLE) {
            VK10.vkCmdWriteTimestamp(commandBuffer, VK10.VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, timestampPool, firstQuery + 1)
            timestampsWritten[slot] = true
        }
        val barrier = VkImageMemoryBarrier.calloc(1, stack)
        barrier[0]
            .sType(VK10.VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER)
            .oldLayout(VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
            .newLayout(VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
            .srcQueueFamilyIndex(VK10.VK_QUEUE_FAMILY_IGNORED)
            .dstQueueFamilyIndex(VK10.VK_QUEUE_FAMILY_IGNORED)
            .image(viewportTarget.image)
            .srcAccessMask(VK10.VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT)
            .dstAccessMask(VK10.VK_ACCESS_SHADER_READ_BIT)
        barrier[0]
            .subresourceRange()
            .aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT)
            .baseMipLevel(0)
            .levelCount(1)
            .baseArrayLayer(0)
            .layerCount(1)
        VK10.vkCmdPipelineBarrier(
            commandBuffer,
            VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT,
            VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT,
            0,
            null,
            null,
            barrier,
        )
        val area = VkRect2D.calloc(stack)
        area.offset().set(0, 0)
        area.extent().set(swapchainWidth, swapchainHeight)
        val clear = VkClearValue.calloc(1, stack)
        val renderPassInfo =
            VkRenderPassBeginInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO)
                .renderPass(renderPass)
                .framebuffer(framebuffers[imageIndex])
                .renderArea(area)
                .pClearValues(clear)
        VK10.vkCmdBeginRenderPass(commandBuffer, renderPassInfo, VK10.VK_SUBPASS_CONTENTS_INLINE)
        drawOverlay?.invoke(commandBuffer, stack)
        VK10.vkCmdEndRenderPass(commandBuffer)
        afterRender?.invoke(commandBuffer, swapchainImages[imageIndex], stack)
        result(VK10.vkEndCommandBuffer(commandBuffer), "end scene command buffer")
    }

    /** Always clears the shadow map so it is in a sampled layout; draws casters only when shadows are on. */
    private fun recordShadowPass(
        commandBuffer: VkCommandBuffer,
        frame: VulkanSceneFrame,
        frameSet: Long,
        shadow: VulkanShadowMap,
        push: ByteBuffer,
        stack: MemoryStack,
    ) {
        val clear = VkClearValue.calloc(1, stack)
        clear[0].depthStencil().depth(1f).stencil(0)
        beginPass(commandBuffer, shadowRenderPass, shadow.framebuffer, shadow.resolution, shadow.resolution, clear, stack)
        if (frame.castsShadows) {
            VK10.vkCmdBindPipeline(commandBuffer, VK10.VK_PIPELINE_BIND_POINT_GRAPHICS, shadowPipeline)
            VK10.vkCmdBindDescriptorSets(
                commandBuffer,
                VK10.VK_PIPELINE_BIND_POINT_GRAPHICS,
                pipelineLayout,
                FRAME_SET,
                stack.longs(frameSet),
                null,
            )
            var boundPipeline = shadowPipeline
            for (draw in frame.shadowDraws) {
                val masked = draw.alpha.mode == AlphaMode.MASK
                val wanted = if (masked) maskShadowPipeline else shadowPipeline
                if (wanted != boundPipeline) {
                    VK10.vkCmdBindPipeline(commandBuffer, VK10.VK_PIPELINE_BIND_POINT_GRAPHICS, wanted)
                    boundPipeline = wanted
                }
                if (masked) bindTexture(commandBuffer, draw, stack)
                bindMesh(commandBuffer, draw.mesh, stack)
                writeDraw(push, draw)
                pushConstants(commandBuffer, push)
                VK10.vkCmdDraw(commandBuffer, draw.mesh.vertexCount, 1, 0, 0)
            }
        }
        VK10.vkCmdEndRenderPass(commandBuffer)
    }

    private fun recordScenePass(
        commandBuffer: VkCommandBuffer,
        frame: VulkanSceneFrame,
        frameSet: Long,
        viewportTarget: VulkanViewportTarget,
        push: ByteBuffer,
        stack: MemoryStack,
    ) {
        val clear = VkClearValue.calloc(if (sampleCount > 1) 3 else 2, stack)
        clear[0]
            .color()
            .float32(0, CLEAR_COLOR)
            .float32(1, CLEAR_COLOR)
            .float32(2, CLEAR_COLOR)
            .float32(3, 1f)
        clear[1].depthStencil().depth(1f).stencil(0)
        beginPass(commandBuffer, offscreenRenderPass, viewportTarget.framebuffer, viewportTarget.width, viewportTarget.height, clear, stack)
        VK10.vkCmdBindDescriptorSets(
            commandBuffer,
            VK10.VK_PIPELINE_BIND_POINT_GRAPHICS,
            pipelineLayout,
            FRAME_SET,
            stack.longs(frameSet),
            null,
        )
        frame.skybox?.let { skybox ->
            VK10.vkCmdBindPipeline(commandBuffer, VK10.VK_PIPELINE_BIND_POINT_GRAPHICS, skyboxPipeline)
            bindMaterial(commandBuffer, skyboxDescriptors[skybox]?.set ?: registerSkybox(skybox, stack), stack)
            val cube = checkNotNull(skyboxCube)
            bindMesh(commandBuffer, cube, stack)
            push.clear()
            frame.skyViewProjection.get(0, push)
            pushConstants(commandBuffer, push)
            VK10.vkCmdDraw(commandBuffer, cube.vertexCount, 1, 0, 0)
        }
        VK10.vkCmdBindPipeline(commandBuffer, VK10.VK_PIPELINE_BIND_POINT_GRAPHICS, scenePipeline)
        var boundPipeline = scenePipeline
        for (draw in frame.draws) {
            // Blended draws come last, so the pipeline changes at most once.
            if (draw.alpha.mode == AlphaMode.BLEND && boundPipeline != blendPipeline) {
                VK10.vkCmdBindPipeline(commandBuffer, VK10.VK_PIPELINE_BIND_POINT_GRAPHICS, blendPipeline)
                boundPipeline = blendPipeline
            }
            bindTexture(commandBuffer, draw, stack)
            VK10.vkCmdBindDescriptorSets(
                commandBuffer,
                VK10.VK_PIPELINE_BIND_POINT_GRAPHICS,
                pipelineLayout,
                NORMAL_SET,
                stack.longs(draw.normalTexture?.let { normalDescriptors[it]?.set ?: registerNormalMap(it, stack) } ?: fallbackSet),
                null,
            ) // unused when the draw's material.z is 0
            bindMesh(commandBuffer, draw.mesh, stack)
            writeDraw(push, draw)
            pushConstants(commandBuffer, push)
            VK10.vkCmdDraw(commandBuffer, draw.mesh.vertexCount, 1, 0, 0)
        }
        if (frame.outline.isNotEmpty()) recordOutline(commandBuffer, frame.outline, viewportTarget, push, stack)
        VK10.vkCmdEndRenderPass(commandBuffer)
    }

    private fun bindTexture(
        commandBuffer: VkCommandBuffer,
        draw: VulkanMeshDraw,
        stack: MemoryStack,
    ) {
        bindMaterial(
            commandBuffer,
            draw.texture?.let { textureDescriptors[it]?.set ?: registerTexture(it, stack) } ?: fallbackSet,
            stack,
        )
    }

    /** Fills [push] with the model matrix, tint and opacity, and material values of [draw]. */
    private fun writeDraw(
        push: ByteBuffer,
        draw: VulkanMeshDraw,
    ) {
        push.clear()
        draw.model.get(0, push)
        val values = push.asFloatBuffer()
        values.position(MATRIX_FLOATS)
        values
            .put(draw.tint.x)
            .put(draw.tint.y)
            .put(draw.tint.z)
            .put(draw.alpha.opacity)
            .put(draw.specular)
            .put(draw.shininess)
            .put(if (draw.normalTexture != null) 1f else 0f)
            .put(draw.alphaPush)
    }

    /** Writes the selection silhouette into stencil, then draws eight offset copies outside it. */
    private fun recordOutline(
        commandBuffer: VkCommandBuffer,
        outline: List<VulkanMeshDraw>,
        viewportTarget: VulkanViewportTarget,
        push: ByteBuffer,
        stack: MemoryStack,
    ) {
        fun drawAll(
            offsetX: Float,
            offsetY: Float,
        ) {
            for (draw in outline) {
                bindMesh(commandBuffer, draw.mesh, stack)
                push.clear()
                draw.model.get(0, push)
                val values = push.asFloatBuffer()
                values.position(MATRIX_FLOATS)
                values
                    .put(offsetX)
                    .put(offsetY)
                    .put(0f)
                    .put(0f)
                    .put(OUTLINE_COLOR[0])
                    .put(OUTLINE_COLOR[1])
                    .put(OUTLINE_COLOR[2])
                    .put(1f)
                pushConstants(commandBuffer, push)
                VK10.vkCmdDraw(commandBuffer, draw.mesh.vertexCount, 1, 0, 0)
            }
        }
        VK10.vkCmdBindPipeline(commandBuffer, VK10.VK_PIPELINE_BIND_POINT_GRAPHICS, outlineMaskPipeline)
        drawAll(0f, 0f)
        VK10.vkCmdBindPipeline(commandBuffer, VK10.VK_PIPELINE_BIND_POINT_GRAPHICS, outlinePipeline)
        for (dx in -1..1) {
            for (dy in -1..1) {
                if (dx == 0 && dy == 0) continue
                drawAll(dx * OUTLINE_PIXELS / viewportTarget.width, dy * OUTLINE_PIXELS / viewportTarget.height)
            }
        }
    }

    private fun beginPass(
        commandBuffer: VkCommandBuffer,
        pass: Long,
        framebuffer: Long,
        width: Int,
        height: Int,
        clear: VkClearValue.Buffer,
        stack: MemoryStack,
    ) {
        val area = VkRect2D.calloc(stack)
        area.offset().set(0, 0)
        area.extent().set(width, height)
        val info =
            VkRenderPassBeginInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO)
                .renderPass(pass)
                .framebuffer(framebuffer)
                .renderArea(area)
                .pClearValues(clear)
        VK10.vkCmdBeginRenderPass(commandBuffer, info, VK10.VK_SUBPASS_CONTENTS_INLINE)
        val viewport = VkViewport.calloc(1, stack)
        viewport[0]
            .x(0f)
            .y(0f)
            .width(width.toFloat())
            .height(height.toFloat())
            .minDepth(0f)
            .maxDepth(1f)
        VK10.vkCmdSetViewport(commandBuffer, 0, viewport)
        VK10.vkCmdSetScissor(commandBuffer, 0, VkRect2D.calloc(1, stack).put(0, area))
    }

    private fun bindMesh(
        commandBuffer: VkCommandBuffer,
        mesh: VulkanPrototypeMesh,
        stack: MemoryStack,
    ) = VK10.vkCmdBindVertexBuffers(commandBuffer, 0, stack.longs(mesh.buffer), stack.longs(0))

    private fun bindMaterial(
        commandBuffer: VkCommandBuffer,
        set: Long,
        stack: MemoryStack,
    ) = VK10.vkCmdBindDescriptorSets(
        commandBuffer,
        VK10.VK_PIPELINE_BIND_POINT_GRAPHICS,
        pipelineLayout,
        MATERIAL_SET,
        stack.longs(set),
        null,
    )

    private fun pushConstants(
        commandBuffer: VkCommandBuffer,
        push: ByteBuffer,
    ) {
        push.clear()
        VK10.vkCmdPushConstants(commandBuffer, pipelineLayout, PUSH_STAGES, 0, push)
    }

    private fun createTimestamps(
        queueFamily: Int,
        stack: MemoryStack,
    ) {
        val count = stack.mallocInt(1)
        VK10.vkGetPhysicalDeviceQueueFamilyProperties(physicalDevice, count, null)
        val families = VkQueueFamilyProperties.calloc(count[0], stack)
        VK10.vkGetPhysicalDeviceQueueFamilyProperties(physicalDevice, count, families)
        if (families[queueFamily].timestampValidBits() == 0) return
        val properties = VkPhysicalDeviceProperties.calloc(stack)
        VK10.vkGetPhysicalDeviceProperties(physicalDevice, properties)
        timestampPeriod = properties.limits().timestampPeriod()
        val info =
            VkQueryPoolCreateInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_QUERY_POOL_CREATE_INFO)
                .queryType(VK10.VK_QUERY_TYPE_TIMESTAMP)
                .queryCount(frameSlots * TIMESTAMPS_PER_FRAME)
        val output = stack.mallocLong(1)
        result(VK10.vkCreateQueryPool(device, info, null, output), "create timestamp query pool")
        timestampPool = output[0]
    }

    /** Reads [slot]'s previous timestamps; its fence has signalled, so the results are available. */
    private fun readTimestamps(
        slot: Int,
        stack: MemoryStack,
    ) {
        if (timestampPool == VK10.VK_NULL_HANDLE || !timestampsWritten[slot]) return
        val values = stack.mallocLong(TIMESTAMPS_PER_FRAME)
        val code =
            VK10.vkGetQueryPoolResults(
                device,
                timestampPool,
                slot * TIMESTAMPS_PER_FRAME,
                TIMESTAMPS_PER_FRAME,
                values,
                Long.SIZE_BYTES.toLong(),
                VK10.VK_QUERY_RESULT_64_BIT,
            )
        if (code == VK10.VK_SUCCESS) {
            gpuMilliseconds = (values[1] - values[0]) * timestampPeriod.toDouble() / NANOSECONDS_PER_MILLISECOND
        }
    }

    private fun createSwapchainTargets(
        swapchain: Long,
        stack: MemoryStack,
    ) {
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
        bindings[0]
            .binding(0)
            .descriptorType(VK10.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
            .descriptorCount(1)
            .stageFlags(VK10.VK_SHADER_STAGE_FRAGMENT_BIT)
        val layoutInfo =
            VkDescriptorSetLayoutCreateInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO)
                .pBindings(bindings)
        val output = stack.mallocLong(1)
        result(VK10.vkCreateDescriptorSetLayout(device, layoutInfo, null, output), "create material descriptor layout")
        textureLayout = output[0]
        fallbackSet = allocateImageSet(fallbackTexture.imageView, fallbackTexture.sampler, stack).set
    }

    private fun createDescriptorPool(stack: MemoryStack): Long {
        val poolSizes = VkDescriptorPoolSize.calloc(1, stack)
        poolSizes[0].type(VK10.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER).descriptorCount(TEXTURES_PER_POOL)
        val poolInfo =
            VkDescriptorPoolCreateInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO)
                .flags(VK10.VK_DESCRIPTOR_POOL_CREATE_FREE_DESCRIPTOR_SET_BIT)
                .maxSets(TEXTURES_PER_POOL)
                .pPoolSizes(poolSizes)
        val output = stack.mallocLong(1)
        result(VK10.vkCreateDescriptorPool(device, poolInfo, null, output), "create material descriptor pool")
        descriptorPools.add(output[0])
        poolUsage[output[0]] = 0
        return output[0]
    }

    /** Allocates a material set from the first pool with room, adding a pool when all are full. */
    private fun allocateImageSet(
        imageView: Long,
        sampler: Long,
        stack: MemoryStack,
    ): TextureDescriptor {
        val pool =
            descriptorPools.firstOrNull { checkNotNull(poolUsage[it]) < TEXTURES_PER_POOL }
                ?: createDescriptorPool(stack)
        val allocation =
            VkDescriptorSetAllocateInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO)
                .descriptorPool(pool)
                .pSetLayouts(stack.longs(textureLayout))
        val output = stack.mallocLong(1)
        result(VK10.vkAllocateDescriptorSets(device, allocation, output), "allocate material descriptor set")
        poolUsage[pool] = checkNotNull(poolUsage[pool]) + 1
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
            .dstArrayElement(0)
            .descriptorType(VK10.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
            .descriptorCount(1)
            .pImageInfo(imageInfo)
        VK10.vkUpdateDescriptorSets(device, write, null)
        return TextureDescriptor(pool, output[0])
    }

    private fun registerTexture(
        sampled: VulkanPrototypeTexture,
        stack: MemoryStack,
    ): Long {
        val descriptor = allocateImageSet(sampled.imageView, sampled.sampler, stack)
        textureDescriptors[sampled] = descriptor
        return descriptor.set
    }

    private fun registerNormalMap(
        sampled: VulkanPrototypeTexture,
        stack: MemoryStack,
    ): Long {
        val descriptor = allocateImageSet(sampled.imageView, sampled.sampler, stack)
        normalDescriptors[sampled] = descriptor
        return descriptor.set
    }

    private fun registerSkybox(
        skybox: VulkanSkybox,
        stack: MemoryStack,
    ): Long {
        val descriptor = allocateImageSet(skybox.imageView, skybox.sampler, stack)
        skyboxDescriptors[skybox] = descriptor
        return descriptor.set
    }

    /** Retires a material descriptor before its image is replaced or released. */
    fun retireTexture(texture: VulkanPrototypeTexture) {
        freeDescriptor(textureDescriptors.remove(texture))
        freeDescriptor(normalDescriptors.remove(texture))
    }

    /** Retires a skybox descriptor before its cube image is released. */
    fun retireSkybox(skybox: VulkanSkybox) = freeDescriptor(skyboxDescriptors.remove(skybox))

    private fun freeDescriptor(descriptor: TextureDescriptor?) {
        descriptor ?: return
        result(VK10.vkDeviceWaitIdle(device), "wait before retiring a material descriptor")
        MemoryStack.stackPush().use { stack ->
            result(
                VK10.vkFreeDescriptorSets(device, descriptor.pool, stack.longs(descriptor.set)),
                "free retired material descriptor",
            )
        }
        poolUsage[descriptor.pool] = checkNotNull(poolUsage[descriptor.pool]) - 1
    }

    private fun createImageView(
        image: Long,
        stack: MemoryStack,
    ): Long {
        val info =
            VkImageViewCreateInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO)
                .image(image)
                .viewType(VK10.VK_IMAGE_VIEW_TYPE_2D)
                .format(format)
        info
            .subresourceRange()
            .aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT)
            .baseMipLevel(0)
            .levelCount(1)
            .baseArrayLayer(0)
            .layerCount(1)
        val output = stack.mallocLong(1)
        result(VK10.vkCreateImageView(device, info, null, output), "create swapchain image view")
        return output[0]
    }

    private fun createRenderPass(
        stack: MemoryStack,
        kind: PassKind,
    ): Long {
        val attachmentStages =
            VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT or
                VK10.VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT or VK10.VK_PIPELINE_STAGE_LATE_FRAGMENT_TESTS_BIT
        val depthStages = VK10.VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT or VK10.VK_PIPELINE_STAGE_LATE_FRAGMENT_TESTS_BIT
        val depthAccess = VK10.VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_READ_BIT or VK10.VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT
        val attachments: VkAttachmentDescription.Buffer
        val subpasses =
            VkSubpassDescription
                .calloc(1, stack)
                .pipelineBindPoint(VK10.VK_PIPELINE_BIND_POINT_GRAPHICS)
        val dependencies: VkSubpassDependency.Buffer
        when (kind) {
            PassKind.SWAPCHAIN -> {
                attachments = VkAttachmentDescription.calloc(1, stack)
                colorAttachment(attachments[0], format, KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR)
                subpasses[0].colorAttachmentCount(1).pColorAttachments(colorReference(stack))
                dependencies = VkSubpassDependency.calloc(1, stack)
                dependencies[0]
                    .srcSubpass(VK10.VK_SUBPASS_EXTERNAL)
                    .dstSubpass(0)
                    .srcStageMask(VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT)
                    .dstStageMask(VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT)
                    .srcAccessMask(0)
                    .dstAccessMask(VK10.VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT)
            }
            PassKind.SCENE -> {
                val multisampled = sampleCount > 1
                attachments = VkAttachmentDescription.calloc(if (multisampled) 3 else 2, stack)
                if (multisampled) {
                    colorAttachment(attachments[0], sceneFormat, VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
                    attachments[0].samples(sampleCount).storeOp(VK10.VK_ATTACHMENT_STORE_OP_DONT_CARE)
                    colorAttachment(attachments[2], sceneFormat, VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
                    attachments[2].loadOp(VK10.VK_ATTACHMENT_LOAD_OP_DONT_CARE)
                } else {
                    colorAttachment(attachments[0], sceneFormat, VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
                }
                attachments[1]
                    .format(depthFormat)
                    .samples(sampleCount)
                    .loadOp(VK10.VK_ATTACHMENT_LOAD_OP_CLEAR)
                    .storeOp(VK10.VK_ATTACHMENT_STORE_OP_DONT_CARE)
                    .stencilLoadOp(VK10.VK_ATTACHMENT_LOAD_OP_CLEAR)
                    .stencilStoreOp(VK10.VK_ATTACHMENT_STORE_OP_DONT_CARE)
                    .initialLayout(VK10.VK_IMAGE_LAYOUT_UNDEFINED)
                    .finalLayout(VK10.VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL)
                subpasses[0]
                    .colorAttachmentCount(1)
                    .pColorAttachments(colorReference(stack))
                    .pDepthStencilAttachment(
                        VkAttachmentReference
                            .calloc(stack)
                            .attachment(1)
                            .layout(VK10.VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL),
                    )
                if (multisampled) {
                    val resolve = VkAttachmentReference.calloc(1, stack)
                    resolve[0].attachment(2).layout(VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
                    subpasses[0].pResolveAttachments(resolve)
                }
                dependencies = VkSubpassDependency.calloc(2, stack)
                // With frames in flight, the previous frame's GUI pass may still sample this image and its
                // scene pass may still write depth; the shadow pass of this frame must finish before sampling.
                dependencies[0]
                    .srcSubpass(VK10.VK_SUBPASS_EXTERNAL)
                    .dstSubpass(0)
                    .srcStageMask(attachmentStages or VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT)
                    .dstStageMask(attachmentStages or VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT)
                    .srcAccessMask(VK10.VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT or VK10.VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT)
                    .dstAccessMask(VK10.VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT or depthAccess or VK10.VK_ACCESS_SHADER_READ_BIT)
                dependencies[1]
                    .srcSubpass(0)
                    .dstSubpass(VK10.VK_SUBPASS_EXTERNAL)
                    .srcStageMask(VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT or VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT)
                    .dstStageMask(VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT or depthStages)
                    .srcAccessMask(VK10.VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT)
                    .dstAccessMask(VK10.VK_ACCESS_SHADER_READ_BIT or VK10.VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT)
            }
            PassKind.SHADOW -> {
                attachments = VkAttachmentDescription.calloc(1, stack)
                attachments[0]
                    .format(VulkanFormats.SHADOW_FORMAT)
                    .samples(VK10.VK_SAMPLE_COUNT_1_BIT)
                    .loadOp(VK10.VK_ATTACHMENT_LOAD_OP_CLEAR)
                    .storeOp(VK10.VK_ATTACHMENT_STORE_OP_STORE)
                    .stencilLoadOp(VK10.VK_ATTACHMENT_LOAD_OP_DONT_CARE)
                    .stencilStoreOp(VK10.VK_ATTACHMENT_STORE_OP_DONT_CARE)
                    .initialLayout(VK10.VK_IMAGE_LAYOUT_UNDEFINED)
                    .finalLayout(VK10.VK_IMAGE_LAYOUT_DEPTH_STENCIL_READ_ONLY_OPTIMAL)
                subpasses[0].pDepthStencilAttachment(
                    VkAttachmentReference
                        .calloc(stack)
                        .attachment(0)
                        .layout(VK10.VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL),
                )
                dependencies = VkSubpassDependency.calloc(2, stack)
                // The previous frame's scene pass may still sample this map: finish those reads before clearing.
                dependencies[0]
                    .srcSubpass(VK10.VK_SUBPASS_EXTERNAL)
                    .dstSubpass(0)
                    .srcStageMask(VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT or depthStages)
                    .dstStageMask(depthStages)
                    .srcAccessMask(VK10.VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT)
                    .dstAccessMask(depthAccess)
                dependencies[1]
                    .srcSubpass(0)
                    .dstSubpass(VK10.VK_SUBPASS_EXTERNAL)
                    .srcStageMask(depthStages)
                    .dstStageMask(VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT)
                    .srcAccessMask(VK10.VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT)
                    .dstAccessMask(VK10.VK_ACCESS_SHADER_READ_BIT)
            }
        }
        val info =
            VkRenderPassCreateInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO)
                .pAttachments(attachments)
                .pSubpasses(subpasses)
                .pDependencies(dependencies)
        val output = stack.mallocLong(1)
        result(VK10.vkCreateRenderPass(device, info, null, output), "create render pass")
        return output[0]
    }

    private fun colorAttachment(
        attachment: VkAttachmentDescription,
        attachmentFormat: Int,
        finalLayout: Int,
    ) {
        attachment
            .format(attachmentFormat)
            .samples(VK10.VK_SAMPLE_COUNT_1_BIT)
            .loadOp(VK10.VK_ATTACHMENT_LOAD_OP_CLEAR)
            .storeOp(VK10.VK_ATTACHMENT_STORE_OP_STORE)
            .stencilLoadOp(VK10.VK_ATTACHMENT_LOAD_OP_DONT_CARE)
            .stencilStoreOp(VK10.VK_ATTACHMENT_STORE_OP_DONT_CARE)
            .initialLayout(VK10.VK_IMAGE_LAYOUT_UNDEFINED)
            .finalLayout(finalLayout)
    }

    private fun colorReference(stack: MemoryStack) =
        VkAttachmentReference.calloc(1, stack).also {
            it[0].attachment(0).layout(VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
        }

    private fun createSwapchainFramebuffer(
        imageView: Long,
        stack: MemoryStack,
    ): Long {
        val info =
            VkFramebufferCreateInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO)
                .renderPass(renderPass)
                .pAttachments(stack.longs(imageView))
                .width(swapchainWidth)
                .height(swapchainHeight)
                .layers(1)
        val output = stack.mallocLong(1)
        result(VK10.vkCreateFramebuffer(device, info, null, output), "create framebuffer")
        return output[0]
    }

    private fun createPipelineLayout(stack: MemoryStack) {
        val pushConstants = VkPushConstantRange.calloc(1, stack)
        pushConstants[0].stageFlags(PUSH_STAGES).offset(0).size(PUSH_CONSTANT_BYTES)
        val layoutInfo =
            VkPipelineLayoutCreateInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO)
                .pSetLayouts(stack.longs(checkNotNull(frameUniforms).layout, textureLayout, textureLayout))
                .pPushConstantRanges(pushConstants)
        val output = stack.mallocLong(1)
        result(VK10.vkCreatePipelineLayout(device, layoutInfo, null, output), "create pipeline layout")
        pipelineLayout = output[0]
    }

    private fun createPipelines() {
        createScenePipelines()
        shadowPipeline =
            createPipeline(
                PipelineSpec(
                    packaged(SHADOW_VERTEX_SHADER),
                    null,
                    shadowRenderPass,
                    attributes = POSITION_ONLY,
                    colorWrite = false,
                ),
            )
        maskShadowPipeline =
            createPipeline(
                PipelineSpec(
                    packaged(MASK_SHADOW_VERTEX_SHADER),
                    packaged(MASK_SHADOW_FRAGMENT_SHADER),
                    shadowRenderPass,
                    attributes = POSITION_AND_UV,
                    colorWrite = false,
                ),
            )
    }

    /** The pipelines of the scene pass, which depend on its sample count. */
    private fun createScenePipelines() {
        replaceSceneShaders(sceneShaders.first, sceneShaders.second)
        skyboxPipeline =
            createPipeline(
                PipelineSpec(
                    packaged(SKYBOX_VERTEX_SHADER),
                    packaged(SKYBOX_FRAGMENT_SHADER),
                    offscreenRenderPass,
                    attributes = POSITION_ONLY,
                    depthWrite = false,
                    depthCompare = VK10.VK_COMPARE_OP_LESS_OR_EQUAL,
                    samples = sampleCount,
                ),
            )
        val outlineVertex = packaged(OUTLINE_VERTEX_SHADER)
        val outlineFragment = packaged(OUTLINE_FRAGMENT_SHADER)
        outlineMaskPipeline =
            createPipeline(
                PipelineSpec(
                    outlineVertex,
                    outlineFragment,
                    offscreenRenderPass,
                    attributes = POSITION_ONLY,
                    depthTest = false,
                    depthWrite = false,
                    stencilCompare = VK10.VK_COMPARE_OP_ALWAYS,
                    stencilWrite = true,
                    colorWrite = false,
                    samples = sampleCount,
                ),
            )
        outlinePipeline =
            createPipeline(
                PipelineSpec(
                    outlineVertex,
                    outlineFragment,
                    offscreenRenderPass,
                    attributes = POSITION_ONLY,
                    depthTest = false,
                    depthWrite = false,
                    stencilCompare = VK10.VK_COMPARE_OP_NOT_EQUAL,
                    samples = sampleCount,
                ),
            )
    }

    private fun createPipeline(spec: PipelineSpec): Long =
        MemoryStack.stackPush().use { stack ->
            val vertexShader = createShaderModule(spec.vertexShader, stack)
            val fragmentShader =
                try {
                    spec.fragmentShader?.let { createShaderModule(it, stack) }
                } catch (
                    error: Throwable,
                ) {
                    VK10.vkDestroyShaderModule(device, vertexShader, null)
                    throw error
                }
            try {
                val name = stack.UTF8(SHADER_ENTRY_POINT)
                val stages = VkPipelineShaderStageCreateInfo.calloc(if (fragmentShader == null) 1 else 2, stack)
                stages[0]
                    .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO)
                    .stage(VK10.VK_SHADER_STAGE_VERTEX_BIT)
                    .module(vertexShader)
                    .pName(name)
                if (fragmentShader != null) {
                    stages[1]
                        .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO)
                        .stage(VK10.VK_SHADER_STAGE_FRAGMENT_BIT)
                        .module(fragmentShader)
                        .pName(name)
                }
                val vertexBinding = VkVertexInputBindingDescription.calloc(1, stack)
                vertexBinding[0].binding(0).stride(FLOATS_PER_VERTEX * Float.SIZE_BYTES).inputRate(VK10.VK_VERTEX_INPUT_RATE_VERTEX)
                val vertexAttributes = VkVertexInputAttributeDescription.calloc(spec.attributes, stack)
                vertexAttributes[0]
                    .location(0)
                    .binding(0)
                    .format(VK10.VK_FORMAT_R32G32B32_SFLOAT)
                    .offset(0)
                if (spec.attributes > POSITION_ONLY) {
                    vertexAttributes[1]
                        .location(1)
                        .binding(0)
                        .format(VK10.VK_FORMAT_R32G32_SFLOAT)
                        .offset(UV_OFFSET_FLOATS * Float.SIZE_BYTES)
                }
                if (spec.attributes == ALL_ATTRIBUTES) {
                    vertexAttributes[2].location(2).binding(0).format(VK10.VK_FORMAT_R32G32B32_SFLOAT).offset(
                        NORMAL_OFFSET_FLOATS * Float.SIZE_BYTES,
                    )
                }
                val vertexInput =
                    VkPipelineVertexInputStateCreateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO)
                        .pVertexBindingDescriptions(vertexBinding)
                        .pVertexAttributeDescriptions(vertexAttributes)
                val assembly =
                    VkPipelineInputAssemblyStateCreateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO)
                        .topology(VK10.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST)
                val viewport =
                    VkPipelineViewportStateCreateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO)
                        .viewportCount(1)
                        .scissorCount(1)
                val dynamic =
                    VkPipelineDynamicStateCreateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_DYNAMIC_STATE_CREATE_INFO)
                        .pDynamicStates(stack.ints(VK10.VK_DYNAMIC_STATE_VIEWPORT, VK10.VK_DYNAMIC_STATE_SCISSOR))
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
                        .rasterizationSamples(spec.samples)
                val depthStencil =
                    VkPipelineDepthStencilStateCreateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_DEPTH_STENCIL_STATE_CREATE_INFO)
                        .depthTestEnable(spec.depthTest)
                        .depthWriteEnable(spec.depthWrite)
                        .depthCompareOp(spec.depthCompare)
                spec.stencilCompare?.let { compare ->
                    val pass = if (spec.stencilWrite) VK10.VK_STENCIL_OP_REPLACE else VK10.VK_STENCIL_OP_KEEP
                    depthStencil.stencilTestEnable(true)
                    listOf(depthStencil.front(), depthStencil.back()).forEach { face: VkStencilOpState ->
                        face
                            .failOp(VK10.VK_STENCIL_OP_KEEP)
                            .passOp(pass)
                            .depthFailOp(VK10.VK_STENCIL_OP_KEEP)
                            .compareOp(compare)
                            .compareMask(STENCIL_MASK)
                            .writeMask(if (spec.stencilWrite) STENCIL_MASK else 0)
                            .reference(OUTLINE_STENCIL_REFERENCE)
                    }
                }
                val colorAttachment = VkPipelineColorBlendAttachmentState.calloc(1, stack)
                colorAttachment[0].colorWriteMask(if (spec.colorWrite) ALL_COLOR_COMPONENTS else 0)
                if (spec.blend) {
                    // The target's alpha stays 1: the editor and game image are composited by ImGui.
                    colorAttachment[0]
                        .blendEnable(true)
                        .srcColorBlendFactor(VK10.VK_BLEND_FACTOR_SRC_ALPHA)
                        .dstColorBlendFactor(VK10.VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA)
                        .colorBlendOp(VK10.VK_BLEND_OP_ADD)
                        .srcAlphaBlendFactor(VK10.VK_BLEND_FACTOR_ZERO)
                        .dstAlphaBlendFactor(VK10.VK_BLEND_FACTOR_ONE)
                        .alphaBlendOp(VK10.VK_BLEND_OP_ADD)
                }
                val blending =
                    VkPipelineColorBlendStateCreateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO)
                if (spec.renderPass != shadowRenderPass) blending.pAttachments(colorAttachment)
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
                    .renderPass(spec.renderPass)
                    .subpass(0)
                val output = stack.mallocLong(1)
                result(VK10.vkCreateGraphicsPipelines(device, VK10.VK_NULL_HANDLE, info, null, output), "create graphics pipeline")
                output[0]
            } finally {
                if (fragmentShader != null) VK10.vkDestroyShaderModule(device, fragmentShader, null)
                VK10.vkDestroyShaderModule(device, vertexShader, null)
            }
        }

    private fun packaged(path: String): ByteBuffer {
        val bytes = checkNotNull(javaClass.getResourceAsStream(path)) { "Missing packaged Vulkan shader: $path" }.use { it.readBytes() }
        return ByteBuffer.allocateDirect(bytes.size).put(bytes).flip()
    }

    private fun createShaderModule(
        code: ByteBuffer,
        stack: MemoryStack,
    ): Long {
        val info =
            VkShaderModuleCreateInfo
                .calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO)
                .pCode(code)
        val output = stack.mallocLong(1)
        result(VK10.vkCreateShaderModule(device, info, null, output), "create shader module")
        return output[0]
    }

    override fun close() {
        destroyScenePass(detachScenePass())
        listOf(shadowPipeline, maskShadowPipeline)
            .filter { it != VK10.VK_NULL_HANDLE }
            .forEach { VK10.vkDestroyPipeline(device, it, null) }
        if (pipelineLayout != VK10.VK_NULL_HANDLE) VK10.vkDestroyPipelineLayout(device, pipelineLayout, null)
        if (timestampPool != VK10.VK_NULL_HANDLE) VK10.vkDestroyQueryPool(device, timestampPool, null)
        descriptorPools.forEach { VK10.vkDestroyDescriptorPool(device, it, null) }
        descriptorPools.clear()
        poolUsage.clear()
        textureDescriptors.clear()
        normalDescriptors.clear()
        skyboxDescriptors.clear()
        if (textureLayout != VK10.VK_NULL_HANDLE) VK10.vkDestroyDescriptorSetLayout(device, textureLayout, null)
        frameUniforms?.close()
        frameUniforms = null
        destroySwapchainTargets()
        shadowMap?.close()
        shadowMap = null
        listOf(renderPass, shadowRenderPass)
            .filter { it != VK10.VK_NULL_HANDLE }
            .forEach { VK10.vkDestroyRenderPass(device, it, null) }
        mesh?.close()
        mesh = null
        skyboxCube?.close()
        skyboxCube = null
        shadowPipeline = VK10.VK_NULL_HANDLE
        maskShadowPipeline = VK10.VK_NULL_HANDLE
        pipelineLayout = VK10.VK_NULL_HANDLE
        timestampPool = VK10.VK_NULL_HANDLE
        textureLayout = VK10.VK_NULL_HANDLE
        renderPass = VK10.VK_NULL_HANDLE
        offscreenRenderPass = VK10.VK_NULL_HANDLE
        shadowRenderPass = VK10.VK_NULL_HANDLE
    }

    private fun result(
        code: Int,
        operation: String,
    ) {
        check(code == VK10.VK_SUCCESS) { "Could not $operation (VkResult $code)." }
    }
}
