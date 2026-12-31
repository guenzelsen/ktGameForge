package io.github.guenzelsen.ktGameForge.graphics.vulkan

import org.lwjgl.glfw.GLFWVulkan
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil.NULL
import org.lwjgl.vulkan.EXTDebugUtils
import org.lwjgl.vulkan.KHRGetPhysicalDeviceProperties2
import org.lwjgl.vulkan.KHRPortabilityEnumeration
import org.lwjgl.vulkan.KHRPortabilitySubset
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
import org.lwjgl.vulkan.VkInstance
import org.lwjgl.vulkan.VkInstanceCreateInfo
import org.lwjgl.vulkan.VkLayerProperties
import org.lwjgl.vulkan.VkPhysicalDevice
import org.lwjgl.vulkan.VkPhysicalDeviceProperties
import org.lwjgl.vulkan.VkQueue
import org.lwjgl.vulkan.VkQueueFamilyProperties
import java.util.concurrent.atomic.AtomicInteger

/** Owns the Vulkan instance, surface, selected device, and graphics/presentation queue. */
internal class VulkanDeviceContext(
    private val window: Long,
) : AutoCloseable {
    private companion object {
        const val VALIDATION_LAYER = "VK_LAYER_KHRONOS_validation"
        const val APPLICATION_NAME = "KtGameForge Vulkan editor"
        const val OPENGL_HINT = "Launch with --legacy to use OpenGL."
    }

    private var instanceValue: VkInstance? = null
    private var surfaceValue = VK10.VK_NULL_HANDLE
    private var deviceValue: VkDevice? = null
    private var messenger = VK10.VK_NULL_HANDLE
    private var callback: VkDebugUtilsMessengerCallbackEXT? = null
    private val validationErrors = AtomicInteger()
    private var physicalDeviceValue: VkPhysicalDevice? = null
    private var queueValue: VkQueue? = null
    var queueFamily = -1
        private set
    var deviceName = ""
        private set

    val instance: VkInstance get() = checkNotNull(instanceValue)
    val surface: Long get() = surfaceValue
    val device: VkDevice get() = checkNotNull(deviceValue)
    val physicalDevice: VkPhysicalDevice get() = checkNotNull(physicalDeviceValue)
    val queue: VkQueue get() = checkNotNull(queueValue)
    val errorCount: Int get() = validationErrors.get()

    init {
        try {
            MemoryStack.stackPush().use { stack ->
                check(VK.getInstanceVersionSupported() >= VK10.VK_API_VERSION_1_0) {
                    "Vulkan 1.0 or newer is required. $OPENGL_HINT"
                }
                val required =
                    checkNotNull(GLFWVulkan.glfwGetRequiredInstanceExtensions()) {
                        "GLFW did not provide Vulkan window-system extensions. $OPENGL_HINT"
                    }
                val available = instanceExtensions(stack)
                val debug = EXTDebugUtils.VK_EXT_DEBUG_UTILS_EXTENSION_NAME in available
                // MoltenVK and other non-conformant drivers are hidden unless portability enumeration is enabled.
                val portability = KHRPortabilityEnumeration.VK_KHR_PORTABILITY_ENUMERATION_EXTENSION_NAME in available
                val optional =
                    buildList {
                        if (debug) add(EXTDebugUtils.VK_EXT_DEBUG_UTILS_EXTENSION_NAME)
                        if (portability) {
                            add(KHRPortabilityEnumeration.VK_KHR_PORTABILITY_ENUMERATION_EXTENSION_NAME)
                            // Required by VK_KHR_portability_subset on Vulkan 1.0 instances.
                            if (KHRGetPhysicalDeviceProperties2.VK_KHR_GET_PHYSICAL_DEVICE_PROPERTIES_2_EXTENSION_NAME in available) {
                                add(KHRGetPhysicalDeviceProperties2.VK_KHR_GET_PHYSICAL_DEVICE_PROPERTIES_2_EXTENSION_NAME)
                            }
                        }
                    }
                val requiredNames = (required.position() until required.limit()).map { required.getStringUTF8(it) }
                val names = (requiredNames + optional).distinct()
                val extensions = stack.mallocPointer(names.size)
                names.forEach { extensions.put(stack.UTF8(it)) }
                extensions.flip()
                val application =
                    VkApplicationInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_APPLICATION_INFO)
                        .pApplicationName(stack.UTF8(APPLICATION_NAME))
                        .apiVersion(VK10.VK_API_VERSION_1_0)
                val create =
                    VkInstanceCreateInfo
                        .calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO)
                        .pApplicationInfo(application)
                        .ppEnabledExtensionNames(extensions)
                        .flags(if (portability) KHRPortabilityEnumeration.VK_INSTANCE_CREATE_ENUMERATE_PORTABILITY_BIT_KHR else 0)
                if (supportsValidationLayer(stack)) create.ppEnabledLayerNames(stack.pointers(stack.UTF8(VALIDATION_LAYER)))
                val pointer = stack.mallocPointer(1)
                result(VK10.vkCreateInstance(create, null, pointer), "create Vulkan instance")
                instanceValue = VkInstance(pointer[0], create)
                if (debug) createMessenger(stack)
                val surfacePointer = stack.mallocLong(1)
                result(GLFWVulkan.glfwCreateWindowSurface(instance, window, null, surfacePointer), "create GLFW Vulkan surface")
                surfaceValue = surfacePointer[0]
                selectDevice(stack)
            }
        } catch (error: Throwable) {
            close()
            val hint = if (error.message.orEmpty().contains(OPENGL_HINT)) "" else " $OPENGL_HINT"
            throw IllegalStateException("Vulkan editor startup failed: ${error.message}$hint", error)
        }
    }

    private fun createMessenger(stack: MemoryStack) {
        callback =
            VkDebugUtilsMessengerCallbackEXT.create { severity, _, data, _ ->
                val message = VkDebugUtilsMessengerCallbackDataEXT.create(data).pMessageString()
                if (severity and EXTDebugUtils.VK_DEBUG_UTILS_MESSAGE_SEVERITY_ERROR_BIT_EXT != 0) validationErrors.incrementAndGet()
                System.err.println("Vulkan validation: $message")
                VK10.VK_FALSE
            }
        val info =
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
                ).pfnUserCallback(callback!!)
        val output = stack.mallocLong(1)
        result(EXTDebugUtils.vkCreateDebugUtilsMessengerEXT(instance, info, null, output), "create Vulkan debug messenger")
        messenger = output[0]
    }

    private fun selectDevice(stack: MemoryStack) {
        val count = stack.mallocInt(1)
        result(VK10.vkEnumeratePhysicalDevices(instance, count, null), "enumerate Vulkan devices")
        check(count[0] > 0) { "No Vulkan GPU was found. Check the installed driver and ICD." }
        val pointers = stack.mallocPointer(count[0])
        result(VK10.vkEnumeratePhysicalDevices(instance, count, pointers), "enumerate Vulkan devices")
        for (index in 0 until count[0]) {
            val candidate = VkPhysicalDevice(pointers[index], instance)
            val family = graphicsPresentFamily(candidate, stack) ?: continue
            val deviceExtensions = MemoryStack.stackPush().use { deviceExtensions(candidate, it) }
            if (KHRSwapchain.VK_KHR_SWAPCHAIN_EXTENSION_NAME !in deviceExtensions) continue
            // The portability subset extension must be enabled whenever a device advertises it.
            val enabled =
                listOfNotNull(
                    KHRSwapchain.VK_KHR_SWAPCHAIN_EXTENSION_NAME,
                    KHRPortabilitySubset.VK_KHR_PORTABILITY_SUBSET_EXTENSION_NAME
                        .takeIf { it in deviceExtensions },
                )
            val enabledNames = stack.mallocPointer(enabled.size)
            enabled.forEach { enabledNames.put(stack.UTF8(it)) }
            enabledNames.flip()
            val queueInfo = VkDeviceQueueCreateInfo.calloc(1, stack)
            queueInfo[0]
                .sType(VK10.VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO)
                .queueFamilyIndex(family)
                .pQueuePriorities(stack.floats(1f))
            val deviceInfo =
                VkDeviceCreateInfo
                    .calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO)
                    .pQueueCreateInfos(queueInfo)
                    .ppEnabledExtensionNames(enabledNames)
            val output = stack.mallocPointer(1)
            result(VK10.vkCreateDevice(candidate, deviceInfo, null, output), "create Vulkan logical device")
            deviceValue = VkDevice(output[0], candidate, deviceInfo)
            physicalDeviceValue = candidate
            queueFamily = family
            VK10.vkGetDeviceQueue(device, family, 0, output)
            check(output[0] != NULL) { "Vulkan graphics/presentation queue is unavailable." }
            queueValue = VkQueue(output[0], device)
            val properties = VkPhysicalDeviceProperties.calloc(stack)
            VK10.vkGetPhysicalDeviceProperties(candidate, properties)
            deviceName = properties.deviceNameString()
            println("Vulkan editor GPU: $deviceName; validation ${if (supportsValidationLayer(stack)) "enabled" else "unavailable"}")
            return
        }
        error("No GPU supports a graphics/presentation queue and ${KHRSwapchain.VK_KHR_SWAPCHAIN_EXTENSION_NAME} for this window.")
    }

    private fun graphicsPresentFamily(
        candidate: VkPhysicalDevice,
        stack: MemoryStack,
    ): Int? {
        val count = stack.mallocInt(1)
        VK10.vkGetPhysicalDeviceQueueFamilyProperties(candidate, count, null)
        val families = VkQueueFamilyProperties.calloc(count[0], stack)
        VK10.vkGetPhysicalDeviceQueueFamilyProperties(candidate, count, families)
        val supported = stack.mallocInt(1)
        for (index in 0 until count[0]) {
            if (families[index].queueFlags() and VK10.VK_QUEUE_GRAPHICS_BIT == 0) continue
            result(KHRSurface.vkGetPhysicalDeviceSurfaceSupportKHR(candidate, index, surface, supported), "query Vulkan surface support")
            if (supported[0] == VK10.VK_TRUE) return index
        }
        return null
    }

    private fun deviceExtensions(
        candidate: VkPhysicalDevice,
        stack: MemoryStack,
    ): Set<String> {
        val count = stack.mallocInt(1)
        result(VK10.vkEnumerateDeviceExtensionProperties(candidate, null as String?, count, null), "enumerate Vulkan device extensions")
        val extensions = VkExtensionProperties.calloc(count[0])
        try {
            result(
                VK10.vkEnumerateDeviceExtensionProperties(candidate, null as String?, count, extensions),
                "enumerate Vulkan device extensions",
            )
            return (0 until count[0]).map { extensions[it].extensionNameString() }.toSet()
        } finally {
            extensions.free()
        }
    }

    private fun instanceExtensions(stack: MemoryStack): Set<String> {
        val count = stack.mallocInt(1)
        result(VK10.vkEnumerateInstanceExtensionProperties(null as String?, count, null), "enumerate Vulkan instance extensions")
        val extensions = VkExtensionProperties.calloc(count[0], stack)
        result(VK10.vkEnumerateInstanceExtensionProperties(null as String?, count, extensions), "enumerate Vulkan instance extensions")
        return (0 until count[0]).map { extensions[it].extensionNameString() }.toSet()
    }

    private fun supportsValidationLayer(stack: MemoryStack): Boolean {
        val count = stack.mallocInt(1)
        result(VK10.vkEnumerateInstanceLayerProperties(count, null), "enumerate Vulkan validation layers")
        val layers = VkLayerProperties.calloc(count[0], stack)
        result(VK10.vkEnumerateInstanceLayerProperties(count, layers), "enumerate Vulkan validation layers")
        return (0 until count[0]).any { layers[it].layerNameString() == VALIDATION_LAYER }
    }

    override fun close() {
        deviceValue?.let {
            VK10.vkDeviceWaitIdle(it)
            VK10.vkDestroyDevice(it, null)
        }
        deviceValue = null
        instanceValue?.let { active ->
            if (surfaceValue != VK10.VK_NULL_HANDLE) KHRSurface.vkDestroySurfaceKHR(active, surfaceValue, null)
            if (messenger != VK10.VK_NULL_HANDLE) EXTDebugUtils.vkDestroyDebugUtilsMessengerEXT(active, messenger, null)
            VK10.vkDestroyInstance(active, null)
        }
        callback?.free()
        callback = null
        instanceValue = null
        surfaceValue = VK10.VK_NULL_HANDLE
        messenger = VK10.VK_NULL_HANDLE
    }

    private fun result(
        code: Int,
        operation: String,
    ) {
        check(code == VK10.VK_SUCCESS) { "Could not $operation (VkResult $code)." }
    }
}
