package io.github.guenzelsen.ktGameForge.graphics.vulkan

import io.github.guenzelsen.ktGameForge.data.Data
import io.github.guenzelsen.ktGameForge.graphics.SceneLighting
import io.github.guenzelsen.ktGameForge.graphics.port.LightSource
import io.github.guenzelsen.ktGameForge.graphics.port.RenderMaterial
import io.github.guenzelsen.ktGameForge.graphics.port.Renderable
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshData
import io.github.guenzelsen.ktGameForge.math.AABB
import io.github.guenzelsen.ktGameForge.math.Bounds
import io.github.guenzelsen.ktGameForge.math.Transform
import org.joml.Matrix4f
import org.joml.Vector3f
import org.lwjgl.glfw.GLFW
import org.lwjgl.glfw.GLFWVulkan
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil.NULL
import org.lwjgl.vulkan.EXTDebugUtils
import org.lwjgl.vulkan.KHRSurface
import org.lwjgl.vulkan.KHRSwapchain
import org.lwjgl.vulkan.VK
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkApplicationInfo
import org.lwjgl.vulkan.VkDebugUtilsMessengerCallbackDataEXT
import org.lwjgl.vulkan.VkDebugUtilsMessengerCallbackEXT
import org.lwjgl.vulkan.VkDebugUtilsMessengerCreateInfoEXT
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkDeviceCreateInfo
import org.lwjgl.vulkan.VkDeviceQueueCreateInfo
import org.lwjgl.vulkan.VkExtensionProperties
import org.lwjgl.vulkan.VkExtent2D
import org.lwjgl.vulkan.VkInstance
import org.lwjgl.vulkan.VkInstanceCreateInfo
import org.lwjgl.vulkan.VkLayerProperties
import org.lwjgl.vulkan.VkPhysicalDevice
import org.lwjgl.vulkan.VkPhysicalDeviceProperties
import org.lwjgl.vulkan.VkQueue
import org.lwjgl.vulkan.VkQueueFamilyProperties
import org.lwjgl.vulkan.VkSurfaceCapabilitiesKHR
import org.lwjgl.vulkan.VkSurfaceFormatKHR
import org.lwjgl.vulkan.VkSwapchainCreateInfoKHR
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger

/** Checks GLFW surface support and creates a Vulkan instance and presentation device. */
object VulkanProbe {
    private const val WINDOW_TITLE = "KtGameForge Vulkan probe"
    private const val WINDOW_WIDTH = 640
    private const val WINDOW_HEIGHT = 480

    /** Sun orientation in degrees: angled down and across the preview objects. */
    private class ProbeMaterial(
        val tint: Vector3f,
    ) {
        companion object {
            val DEFAULT = ProbeMaterial(Vector3f(1f))
        }
    }

    private const val PROBE_SUN_PITCH = -45f
    private const val PROBE_SUN_YAW = 30f
    private const val VALIDATION_LAYER = "VK_LAYER_KHRONOS_validation"
    private val REQUIRED_API_VERSION = VK10.VK_API_VERSION_1_0

    /** Runs the opt-in device probe and releases every native resource before returning. */
    fun run() {
        try {
            VulkanWindow(WINDOW_TITLE, WINDOW_WIDTH, WINDOW_HEIGHT, visible = false).use { window ->
                probe(window.handle)
            }
        } catch (error: Throwable) {
            throw IllegalStateException("Vulkan probe failed: ${error.message} OpenGL remains available with --legacy.", error)
        }
    }

    private fun probe(window: Long) {
        MemoryStack.stackPush().use { stack ->
            val requiredExtensions =
                checkNotNull(GLFWVulkan.glfwGetRequiredInstanceExtensions()) {
                    "GLFW did not report the instance extensions needed for this window system."
                }
            val debugAvailable = supportsDebugUtils()
            val extensions = stack.mallocPointer(requiredExtensions.remaining() + if (debugAvailable) 1 else 0)
            for (index in requiredExtensions.position() until requiredExtensions.limit()) extensions.put(requiredExtensions[index])
            if (debugAvailable) extensions.put(stack.UTF8(EXTDebugUtils.VK_EXT_DEBUG_UTILS_EXTENSION_NAME))
            extensions.flip()
            val validationAvailable = supportsValidationLayer()
            val loaderVersion = VK.getInstanceVersionSupported()
            check(loaderVersion >= REQUIRED_API_VERSION) { "Vulkan 1.0 or newer is required." }
            val appInfo =
                VkApplicationInfo
                    .calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_APPLICATION_INFO)
                    .pApplicationName(stack.UTF8(WINDOW_TITLE))
                    .apiVersion(REQUIRED_API_VERSION)
            val instanceInfo =
                VkInstanceCreateInfo
                    .calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO)
                    .pApplicationInfo(appInfo)
                    .ppEnabledExtensionNames(extensions)
            if (validationAvailable) instanceInfo.ppEnabledLayerNames(stack.pointers(stack.UTF8(VALIDATION_LAYER)))
            val instancePointer = stack.mallocPointer(1)
            result(VK10.vkCreateInstance(instanceInfo, null, instancePointer), "create Vulkan instance")
            val instance = VkInstance(instancePointer[0], instanceInfo)
            val validationErrors = AtomicInteger()
            val callback =
                if (debugAvailable) {
                    VkDebugUtilsMessengerCallbackEXT.create { severity, _, callbackData, _ ->
                        val message = VkDebugUtilsMessengerCallbackDataEXT.create(callbackData).pMessageString()
                        if (severity and EXTDebugUtils.VK_DEBUG_UTILS_MESSAGE_SEVERITY_ERROR_BIT_EXT !=
                            0
                        ) {
                            validationErrors.incrementAndGet()
                        }
                        System.err.println(
                            "Vulkan ${if (severity and EXTDebugUtils.VK_DEBUG_UTILS_MESSAGE_SEVERITY_ERROR_BIT_EXT != 0) "error" else "warning"}: $message",
                        )
                        VK10.VK_FALSE
                    }
                } else {
                    null
                }
            var messenger = NULL
            try {
                if (callback != null) {
                    val debugInfo =
                        VkDebugUtilsMessengerCreateInfoEXT
                            .calloc(stack)
                            .sType(EXTDebugUtils.VK_STRUCTURE_TYPE_DEBUG_UTILS_MESSENGER_CREATE_INFO_EXT)
                            .messageSeverity(
                                EXTDebugUtils.VK_DEBUG_UTILS_MESSAGE_SEVERITY_WARNING_BIT_EXT or
                                    EXTDebugUtils.VK_DEBUG_UTILS_MESSAGE_SEVERITY_ERROR_BIT_EXT,
                            ).messageType(
                                EXTDebugUtils.VK_DEBUG_UTILS_MESSAGE_TYPE_GENERAL_BIT_EXT or
                                    EXTDebugUtils.VK_DEBUG_UTILS_MESSAGE_TYPE_VALIDATION_BIT_EXT or
                                    EXTDebugUtils.VK_DEBUG_UTILS_MESSAGE_TYPE_PERFORMANCE_BIT_EXT,
                            ).pfnUserCallback(callback)
                    val messengerPointer = stack.mallocLong(1)
                    result(
                        EXTDebugUtils.vkCreateDebugUtilsMessengerEXT(instance, debugInfo, null, messengerPointer),
                        "create debug messenger",
                    )
                    messenger = messengerPointer[0]
                }
                println(
                    "Vulkan diagnostics: ${if (validationAvailable) VALIDATION_LAYER else "validation layer unavailable"}; ${if (debugAvailable) "debug utils enabled" else "debug utils unavailable"}",
                )
                val surfacePointer = stack.mallocLong(1)
                result(GLFWVulkan.glfwCreateWindowSurface(instance, window, null, surfacePointer), "create GLFW surface")
                val surface = surfacePointer[0]
                try {
                    val description = probeDevice(instance, surface, window, stack)
                    check(validationErrors.get() == 0) { "Vulkan reported ${validationErrors.get()} validation errors." }
                    println(description)
                } finally {
                    KHRSurface.vkDestroySurfaceKHR(instance, surface, null)
                }
            } finally {
                if (messenger != NULL) EXTDebugUtils.vkDestroyDebugUtilsMessengerEXT(instance, messenger, null)
                callback?.free()
                VK10.vkDestroyInstance(instance, null)
            }
        }
    }

    private fun supportsDebugUtils(): Boolean =
        MemoryStack.stackPush().use { stack ->
            val count = stack.mallocInt(1)
            result(VK10.vkEnumerateInstanceExtensionProperties(null as String?, count, null), "enumerate instance extensions")
            val extensions = VkExtensionProperties.calloc(count[0], stack)
            result(VK10.vkEnumerateInstanceExtensionProperties(null as String?, count, extensions), "enumerate instance extensions")
            (0 until count[0]).any { extensions[it].extensionNameString() == EXTDebugUtils.VK_EXT_DEBUG_UTILS_EXTENSION_NAME }
        }

    private fun supportsValidationLayer(): Boolean =
        MemoryStack.stackPush().use { stack ->
            val count = stack.mallocInt(1)
            result(VK10.vkEnumerateInstanceLayerProperties(count, null), "enumerate validation layers")
            val layers = VkLayerProperties.calloc(count[0], stack)
            result(VK10.vkEnumerateInstanceLayerProperties(count, layers), "enumerate validation layers")
            (0 until count[0]).any { layers[it].layerNameString() == VALIDATION_LAYER }
        }

    private fun probeDevice(
        instance: VkInstance,
        surface: Long,
        window: Long,
        stack: MemoryStack,
    ): String {
        val count = stack.mallocInt(1)
        result(VK10.vkEnumeratePhysicalDevices(instance, count, null), "enumerate Vulkan devices")
        check(count[0] > 0) { "No Vulkan physical device was found. Check the GPU driver and Vulkan ICD." }
        val devices = stack.mallocPointer(count[0])
        result(VK10.vkEnumeratePhysicalDevices(instance, count, devices), "enumerate Vulkan devices")
        for (index in 0 until count[0]) {
            val physicalDevice = VkPhysicalDevice(devices[index], instance)
            val family = graphicsPresentFamily(physicalDevice, surface, stack) ?: continue
            if (!supportsSwapchain(physicalDevice)) continue
            val properties = VkPhysicalDeviceProperties.calloc(stack)
            VK10.vkGetPhysicalDeviceProperties(physicalDevice, properties)
            val deviceName = properties.deviceNameString()
            val queues = VkDeviceQueueCreateInfo.calloc(1, stack)
            queues[0]
                .sType(VK10.VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO)
                .queueFamilyIndex(family)
                .pQueuePriorities(stack.floats(1f))
            val deviceInfo =
                VkDeviceCreateInfo
                    .calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO)
                    .pQueueCreateInfos(queues)
                    .ppEnabledExtensionNames(stack.pointers(stack.UTF8(KHRSwapchain.VK_KHR_SWAPCHAIN_EXTENSION_NAME)))
            val devicePointer = stack.mallocPointer(1)
            result(VK10.vkCreateDevice(physicalDevice, deviceInfo, null, devicePointer), "create Vulkan device")
            val device = VkDevice(devicePointer[0], physicalDevice, deviceInfo)
            try {
                val queuePointer = stack.mallocPointer(1)
                VK10.vkGetDeviceQueue(device, family, 0, queuePointer)
                check(queuePointer[0] != NULL) { "Graphics/presentation queue was unavailable." }
                val queue = VkQueue(queuePointer[0], device)
                GLFW.glfwShowWindow(window)
                GLFW.glfwPollEvents()
                val framebufferWidth = intArrayOf(0)
                val framebufferHeight = intArrayOf(0)
                GLFW.glfwGetFramebufferSize(window, framebufferWidth, framebufferHeight)
                println("Vulkan window framebuffer: ${framebufferWidth[0]}x${framebufferHeight[0]}")
                probeSwapchain(physicalDevice, device, queue, family, surface, window, stack)
                GLFW.glfwSetWindowSize(window, 800, 600)
                GLFW.glfwPollEvents()
                val resizedWidth = intArrayOf(0)
                val resizedHeight = intArrayOf(0)
                GLFW.glfwGetFramebufferSize(window, resizedWidth, resizedHeight)
                check(resizedWidth[0] > 0 && resizedHeight[0] > 0) { "Resized Vulkan window has no framebuffer." }
                println("Vulkan resized framebuffer: ${resizedWidth[0]}x${resizedHeight[0]}")
                probeSwapchain(physicalDevice, device, queue, family, surface, window, stack)
                GLFW.glfwIconifyWindow(window)
                GLFW.glfwWaitEventsTimeout(0.1)
                val iconified = GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE
                println("Vulkan iconify acknowledged: $iconified")
                GLFW.glfwRestoreWindow(window)
                GLFW.glfwPollEvents()
                val restoredWidth = intArrayOf(0)
                val restoredHeight = intArrayOf(0)
                GLFW.glfwGetFramebufferSize(window, restoredWidth, restoredHeight)
                check(restoredWidth[0] > 0 && restoredHeight[0] > 0) { "Vulkan window did not restore a usable framebuffer." }
                println("Vulkan restored framebuffer: ${restoredWidth[0]}x${restoredHeight[0]}")
                val imageCount = probeSwapchain(physicalDevice, device, queue, family, surface, window, stack)
                return "Vulkan probe passed: $deviceName; loader API ${version(
                    loaderVersion(),
                )}; device API ${version(
                    properties.apiVersion(),
                )}; graphics/present queue $family; $imageCount swapchain images; required device extension ${KHRSwapchain.VK_KHR_SWAPCHAIN_EXTENSION_NAME}"
            } finally {
                VK10.vkDestroyDevice(device, null)
            }
        }
        error("No device provides a graphics/presentation queue and ${KHRSwapchain.VK_KHR_SWAPCHAIN_EXTENSION_NAME} for this window.")
    }

    private fun probeSwapchain(
        physicalDevice: VkPhysicalDevice,
        device: VkDevice,
        queue: VkQueue,
        queueFamily: Int,
        surface: Long,
        window: Long,
        stack: MemoryStack,
    ): Int {
        val capabilities = VkSurfaceCapabilitiesKHR.calloc(stack)
        result(KHRSurface.vkGetPhysicalDeviceSurfaceCapabilitiesKHR(physicalDevice, surface, capabilities), "query surface capabilities")
        val requiredUsage = VK10.VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT or VK10.VK_IMAGE_USAGE_TRANSFER_DST_BIT
        check(capabilities.supportedUsageFlags() and requiredUsage == requiredUsage) {
            "The window surface cannot be used for color attachments and transfer clears."
        }
        val formatCount = stack.mallocInt(1)
        result(KHRSurface.vkGetPhysicalDeviceSurfaceFormatsKHR(physicalDevice, surface, formatCount, null), "enumerate surface formats")
        check(formatCount[0] > 0) { "The window surface has no supported image formats." }
        val formats = VkSurfaceFormatKHR.calloc(formatCount[0], stack)
        result(KHRSurface.vkGetPhysicalDeviceSurfaceFormatsKHR(physicalDevice, surface, formatCount, formats), "enumerate surface formats")
        val chosenFormat =
            (0 until formatCount[0])
                .map { formats[it] }
                .firstOrNull {
                    it.format() == VK10.VK_FORMAT_B8G8R8A8_SRGB &&
                        it.colorSpace() == KHRSurface.VK_COLOR_SPACE_SRGB_NONLINEAR_KHR
                }
                ?: formats[0]
        val modeCount = stack.mallocInt(1)
        result(KHRSurface.vkGetPhysicalDeviceSurfacePresentModesKHR(physicalDevice, surface, modeCount, null), "enumerate present modes")
        val modes = stack.mallocInt(modeCount[0])
        result(KHRSurface.vkGetPhysicalDeviceSurfacePresentModesKHR(physicalDevice, surface, modeCount, modes), "enumerate present modes")
        check((0 until modeCount[0]).any { modes[it] == KHRSurface.VK_PRESENT_MODE_FIFO_KHR }) {
            "The window surface has no FIFO presentation mode."
        }
        val extent = VkExtent2D.calloc(stack)
        if (capabilities.currentExtent().width() == -1) {
            val framebufferWidth = intArrayOf(0)
            val framebufferHeight = intArrayOf(0)
            GLFW.glfwGetFramebufferSize(window, framebufferWidth, framebufferHeight)
            check(
                framebufferWidth[0] > 0 && framebufferHeight[0] > 0,
            ) { "Vulkan framebuffer is minimized; defer swapchain creation until restored." }
            extent.width(framebufferWidth[0].coerceIn(capabilities.minImageExtent().width(), capabilities.maxImageExtent().width()))
            extent.height(framebufferHeight[0].coerceIn(capabilities.minImageExtent().height(), capabilities.maxImageExtent().height()))
        } else {
            extent.set(capabilities.currentExtent())
        }
        val desiredImageCount = capabilities.minImageCount() + 1
        val imageCount =
            if (capabilities.maxImageCount() ==
                0
            ) {
                desiredImageCount
            } else {
                desiredImageCount.coerceAtMost(capabilities.maxImageCount())
            }
        val compositeAlpha =
            listOf(
                KHRSurface.VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR,
                KHRSurface.VK_COMPOSITE_ALPHA_PRE_MULTIPLIED_BIT_KHR,
                KHRSurface.VK_COMPOSITE_ALPHA_POST_MULTIPLIED_BIT_KHR,
                KHRSurface.VK_COMPOSITE_ALPHA_INHERIT_BIT_KHR,
            ).first { capabilities.supportedCompositeAlpha() and it != 0 }
        val swapchainInfo =
            VkSwapchainCreateInfoKHR
                .calloc(stack)
                .sType(KHRSwapchain.VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR)
                .surface(surface)
                .minImageCount(imageCount)
                .imageFormat(chosenFormat.format())
                .imageColorSpace(chosenFormat.colorSpace())
                .imageExtent(extent)
                .imageArrayLayers(1)
                .imageUsage(requiredUsage)
                .imageSharingMode(VK10.VK_SHARING_MODE_EXCLUSIVE)
                .preTransform(capabilities.currentTransform())
                .compositeAlpha(compositeAlpha)
                .presentMode(KHRSurface.VK_PRESENT_MODE_FIFO_KHR)
                .clipped(true)
        val swapchainPointer = stack.mallocLong(1)
        result(KHRSwapchain.vkCreateSwapchainKHR(device, swapchainInfo, null, swapchainPointer), "create swapchain")
        try {
            val actualCount = stack.mallocInt(1)
            result(KHRSwapchain.vkGetSwapchainImagesKHR(device, swapchainPointer[0], actualCount, null), "query swapchain images")
            val frames =
                ClasspathFiles().use { assets ->
                    VulkanPrototypeTexture
                        .fromFile(
                            device,
                            physicalDevice,
                            queue,
                            queueFamily,
                            assets.file("textures/texture.png").toString(),
                        ).use { importedTexture ->
                            check(
                                importedTexture.imageView != VK10.VK_NULL_HANDLE,
                            ) { "Bundled Vulkan texture upload produced no image view." }
                            VulkanPrototypeTexture(device, physicalDevice, queue, queueFamily).use { texture ->
                                VulkanPrototypeTexture.white(device, physicalDevice, queue, queueFamily).use { white ->
                                    VulkanScenePipeline(
                                        device,
                                        physicalDevice,
                                        queueFamily,
                                        swapchainPointer[0],
                                        chosenFormat.format(),
                                        extent.width(),
                                        extent.height(),
                                        white,
                                    ).use { pipeline ->
                                        VulkanPrototypeMesh(
                                            device,
                                            physicalDevice,
                                            MeshData(Data.vertices, Data.textCoords, Data.normals, Data.indices),
                                        ).use { cube ->
                                            VulkanPrototypeImGui(
                                                device,
                                                physicalDevice,
                                                queue,
                                                queueFamily,
                                                window,
                                                pipeline.renderPassHandle,
                                                extent.width(),
                                                extent.height(),
                                                pipeline.previewImageView,
                                                pipeline.previewSampler,
                                                outputFormat = chosenFormat.format(),
                                            ).use { gui ->
                                                val thumbnail = gui.registerImage(importedTexture.imageView, importedTexture.sampler)
                                                try {
                                                    var cameraX = 0f
                                                    var cameraY = 0f
                                                    var distance = 3f
                                                    val previewScene =
                                                        ProbeScene(
                                                            listOf(
                                                                probeDraw(
                                                                    pipeline.prototypeMesh,
                                                                    texture,
                                                                    Vector3f(-0.55f, 0f, 0f),
                                                                    0.72f,
                                                                    ProbeMaterial.DEFAULT,
                                                                ),
                                                                probeDraw(
                                                                    cube,
                                                                    importedTexture,
                                                                    Vector3f(0.8f, 0f, -0.4f),
                                                                    0.65f,
                                                                    ProbeMaterial(Vector3f(0.75f, 1f, 0.85f)),
                                                                ),
                                                            ),
                                                            listOf(
                                                                LightSource(
                                                                    directional = true,
                                                                    world =
                                                                        Transform()
                                                                            .also {
                                                                                it.rotation.set(
                                                                                    PROBE_SUN_PITCH,
                                                                                    PROBE_SUN_YAW,
                                                                                    0f,
                                                                                )
                                                                            }.getWorldMatrix(),
                                                                    color = Vector3f(1f),
                                                                    intensity = 1f,
                                                                    range = 20f,
                                                                ),
                                                            ),
                                                        )
                                                    val renderedFrames =
                                                        VulkanClearFrames.run(
                                                            window,
                                                            device,
                                                            queue,
                                                            queueFamily,
                                                            swapchainPointer[0],
                                                        ) { commandBuffer, imageIndex, frameStack ->
                                                            gui.beginFrame(thumbnail)
                                                            if (GLFW.glfwGetKey(window, GLFW.GLFW_KEY_A) ==
                                                                GLFW.GLFW_PRESS
                                                            ) {
                                                                cameraX -= 0.05f
                                                            }
                                                            if (GLFW.glfwGetKey(window, GLFW.GLFW_KEY_D) ==
                                                                GLFW.GLFW_PRESS
                                                            ) {
                                                                cameraX += 0.05f
                                                            }
                                                            if (GLFW.glfwGetKey(window, GLFW.GLFW_KEY_Q) ==
                                                                GLFW.GLFW_PRESS
                                                            ) {
                                                                cameraY -= 0.05f
                                                            }
                                                            if (GLFW.glfwGetKey(window, GLFW.GLFW_KEY_E) ==
                                                                GLFW.GLFW_PRESS
                                                            ) {
                                                                cameraY += 0.05f
                                                            }
                                                            if (GLFW.glfwGetKey(window, GLFW.GLFW_KEY_W) ==
                                                                GLFW.GLFW_PRESS
                                                            ) {
                                                                distance -= 0.05f
                                                            }
                                                            if (GLFW.glfwGetKey(window, GLFW.GLFW_KEY_S) ==
                                                                GLFW.GLFW_PRESS
                                                            ) {
                                                                distance += 0.05f
                                                            }
                                                            val camera =
                                                                Matrix4f().setPerspective(
                                                                    Math.toRadians(60.0).toFloat(),
                                                                    extent.width().toFloat() / extent.height(),
                                                                    0.1f,
                                                                    100f,
                                                                    true,
                                                                )
                                                            camera.m11(-camera.m11())
                                                            camera.translate(-cameraX, -cameraY, -distance)
                                                            val collected = VulkanSceneDraws.collect(previewScene, camera)
                                                            check(
                                                                collected.draws.size == 2,
                                                            ) {
                                                                "Vulkan scene collector returned ${collected.draws.size} of 2 expected meshes."
                                                            }
                                                            val frame =
                                                                VulkanSceneFrame(
                                                                    camera,
                                                                    camera,
                                                                    Vector3f(cameraX, cameraY, distance),
                                                                    SceneLighting.collect(previewScene, zZeroToOne = true),
                                                                    0f,
                                                                    1,
                                                                    collected.draws,
                                                                    collected.shadowDraws,
                                                                )
                                                            pipeline.record(commandBuffer, imageIndex, 0, frame, frameStack, gui::record)
                                                        }
                                                    check(gui.submittedCommands > 0) { "ImGui produced no Vulkan draw commands." }
                                                    println("Vulkan ImGui draw commands: ${gui.submittedCommands}")
                                                    val screenshot = Files.createTempFile("kge-vulkan-scene-", ".png")
                                                    VulkanPrototypeCapture.save(
                                                        device,
                                                        physicalDevice,
                                                        queue,
                                                        queueFamily,
                                                        pipeline.previewImage,
                                                        pipeline.sceneFormat,
                                                        extent.width(),
                                                        extent.height(),
                                                        screenshot,
                                                    )
                                                    println("Vulkan scene capture: $screenshot")
                                                    pipeline.retireTexture(importedTexture)
                                                    renderedFrames
                                                } finally {
                                                    gui.retireImage(thumbnail)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                }
            println("Vulkan mesh frames presented: $frames")
            return actualCount[0]
        } finally {
            KHRSwapchain.vkDestroySwapchainKHR(device, swapchainPointer[0], null)
        }
    }

    private fun graphicsPresentFamily(
        device: VkPhysicalDevice,
        surface: Long,
        stack: MemoryStack,
    ): Int? {
        val count = stack.mallocInt(1)
        VK10.vkGetPhysicalDeviceQueueFamilyProperties(device, count, null)
        val families = VkQueueFamilyProperties.calloc(count[0], stack)
        VK10.vkGetPhysicalDeviceQueueFamilyProperties(device, count, families)
        val supported = stack.mallocInt(1)
        for (index in 0 until count[0]) {
            if (families[index].queueFlags() and VK10.VK_QUEUE_GRAPHICS_BIT == 0) continue
            result(KHRSurface.vkGetPhysicalDeviceSurfaceSupportKHR(device, index, surface, supported), "query presentation support")
            if (supported[0] == VK10.VK_TRUE) return index
        }
        return null
    }

    private fun supportsSwapchain(device: VkPhysicalDevice): Boolean =
        MemoryStack.stackPush().use { extensionStack ->
            val count = extensionStack.mallocInt(1)
            result(VK10.vkEnumerateDeviceExtensionProperties(device, null as String?, count, null), "enumerate device extensions")
            val extensions = VkExtensionProperties.calloc(count[0], extensionStack)
            result(VK10.vkEnumerateDeviceExtensionProperties(device, null as String?, count, extensions), "enumerate device extensions")
            (0 until count[0]).any { extensions[it].extensionNameString() == KHRSwapchain.VK_KHR_SWAPCHAIN_EXTENSION_NAME }
        }

    private fun loaderVersion(): Int = VK.getInstanceVersionSupported()

    private fun version(encoded: Int): String = "${VK10.VK_API_VERSION_MAJOR(encoded)}.${VK10.VK_API_VERSION_MINOR(encoded)}.${VK10.VK_API_VERSION_PATCH(encoded)}"

    private fun probeDraw(
        mesh: VulkanPrototypeMesh,
        texture: VulkanPrototypeTexture,
        position: Vector3f,
        scale: Float,
        material: ProbeMaterial,
    ): Renderable {
        val model =
            Transform()
                .also {
                    it.position.set(position)
                    it.scale.set(scale)
                }.getWorldMatrix()
        return Renderable(
            mesh,
            texture,
            model,
            Bounds.transform(AABB(mesh.min, mesh.max), model),
            RenderMaterial(material.tint, VulkanMeshDraw.DEFAULT_SPECULAR, VulkanMeshDraw.DEFAULT_SHININESS),
        )
    }

    private fun result(
        code: Int,
        operation: String,
    ) {
        check(code == VK10.VK_SUCCESS) { "Could not $operation (VkResult $code)." }
    }
}
