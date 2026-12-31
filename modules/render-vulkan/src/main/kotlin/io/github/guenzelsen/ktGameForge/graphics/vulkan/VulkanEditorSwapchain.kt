package io.github.guenzelsen.ktGameForge.graphics.vulkan

import org.lwjgl.glfw.GLFW
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.KHRSurface
import org.lwjgl.vulkan.KHRSwapchain
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkExtent2D
import org.lwjgl.vulkan.VkSurfaceCapabilitiesKHR
import org.lwjgl.vulkan.VkSurfaceFormatKHR
import org.lwjgl.vulkan.VkSwapchainCreateInfoKHR

/** Owns a swapchain for the current nonzero GLFW framebuffer size, presenting as [VulkanPresentModes] chooses. */
internal class VulkanEditorSwapchain(
    private val context: VulkanDeviceContext,
    window: Long,
    val vsync: Boolean,
    previousSwapchain: Long = VK10.VK_NULL_HANDLE,
) : AutoCloseable {
    var handle = VK10.VK_NULL_HANDLE
        private set
    val format: Int
    val width: Int
    val height: Int
    val supportsCapture: Boolean

    /** GLFW framebuffer size this swapchain was created for; the extent may differ after surface clamping. */
    val requestedWidth: Int
    val requestedHeight: Int

    init {
        val framebufferWidth = intArrayOf(0)
        val framebufferHeight = intArrayOf(0)
        GLFW.glfwGetFramebufferSize(window, framebufferWidth, framebufferHeight)
        require(framebufferWidth[0] > 0 && framebufferHeight[0] > 0) {
            "Vulkan swapchain creation requires a nonzero framebuffer; wait until the window is restored."
        }
        requestedWidth = framebufferWidth[0]
        requestedHeight = framebufferHeight[0]
        MemoryStack.stackPush().use { stack ->
            val capabilities = VkSurfaceCapabilitiesKHR.calloc(stack)
            result(
                KHRSurface.vkGetPhysicalDeviceSurfaceCapabilitiesKHR(context.physicalDevice, context.surface, capabilities),
                "query Vulkan surface capabilities",
            )
            check(capabilities.supportedUsageFlags() and VK10.VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT != 0) {
                "Vulkan window surface does not support color attachments."
            }
            supportsCapture = capabilities.supportedUsageFlags() and VK10.VK_IMAGE_USAGE_TRANSFER_SRC_BIT != 0
            val formatCount = stack.mallocInt(1)
            result(
                KHRSurface.vkGetPhysicalDeviceSurfaceFormatsKHR(context.physicalDevice, context.surface, formatCount, null),
                "count Vulkan surface formats",
            )
            check(formatCount[0] > 0) { "Vulkan window surface has no supported format." }
            val formats = VkSurfaceFormatKHR.calloc(formatCount[0], stack)
            result(
                KHRSurface.vkGetPhysicalDeviceSurfaceFormatsKHR(context.physicalDevice, context.surface, formatCount, formats),
                "list Vulkan surface formats",
            )
            val available =
                (0 until formatCount[0])
                    .map { formats[it] }
                    .filter { it.colorSpace() == KHRSurface.VK_COLOR_SPACE_SRGB_NONLINEAR_KHR }
            val chosen =
                VulkanFormats.PREFERRED_PRESENT_FORMATS.firstNotNullOfOrNull { preferred ->
                    available.firstOrNull { it.format() == preferred }
                } ?: formats[0]
            format = chosen.format()
            val modeCount = stack.mallocInt(1)
            result(
                KHRSurface.vkGetPhysicalDeviceSurfacePresentModesKHR(context.physicalDevice, context.surface, modeCount, null),
                "count Vulkan presentation modes",
            )
            val modes = stack.mallocInt(modeCount[0])
            result(
                KHRSurface.vkGetPhysicalDeviceSurfacePresentModesKHR(context.physicalDevice, context.surface, modeCount, modes),
                "list Vulkan presentation modes",
            )
            val presentModes = (0 until modeCount[0]).map { modes[it] }.toSet()
            check(KHRSurface.VK_PRESENT_MODE_FIFO_KHR in presentModes) {
                "Vulkan window surface does not support FIFO presentation."
            }
            val extent = VkExtent2D.calloc(stack)
            if (capabilities.currentExtent().width() == -1) {
                extent.width(framebufferWidth[0].coerceIn(capabilities.minImageExtent().width(), capabilities.maxImageExtent().width()))
                extent.height(framebufferHeight[0].coerceIn(capabilities.minImageExtent().height(), capabilities.maxImageExtent().height()))
            } else {
                extent.set(capabilities.currentExtent())
            }
            width = extent.width()
            height = extent.height()
            val desiredCount = capabilities.minImageCount() + 1
            val imageCount =
                if (capabilities.maxImageCount() ==
                    0
                ) {
                    desiredCount
                } else {
                    desiredCount.coerceAtMost(capabilities.maxImageCount())
                }
            val alpha =
                listOf(
                    KHRSurface.VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR,
                    KHRSurface.VK_COMPOSITE_ALPHA_PRE_MULTIPLIED_BIT_KHR,
                    KHRSurface.VK_COMPOSITE_ALPHA_POST_MULTIPLIED_BIT_KHR,
                    KHRSurface.VK_COMPOSITE_ALPHA_INHERIT_BIT_KHR,
                ).firstOrNull { capabilities.supportedCompositeAlpha() and it != 0 }
                    ?: error("Vulkan window surface has no supported alpha compositing mode.")
            val create =
                VkSwapchainCreateInfoKHR
                    .calloc(stack)
                    .sType(KHRSwapchain.VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR)
                    .surface(context.surface)
                    .minImageCount(imageCount)
                    .imageFormat(format)
                    .imageColorSpace(chosen.colorSpace())
                    .imageExtent(extent)
                    .imageArrayLayers(1)
                    .imageUsage(
                        VK10.VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT or
                            if (supportsCapture) VK10.VK_IMAGE_USAGE_TRANSFER_SRC_BIT else 0,
                    ).imageSharingMode(VK10.VK_SHARING_MODE_EXCLUSIVE)
                    .preTransform(capabilities.currentTransform())
                    .compositeAlpha(alpha)
                    .presentMode(VulkanPresentModes.choose(presentModes, vsync))
                    .oldSwapchain(previousSwapchain)
                    .clipped(true)
            val output = stack.mallocLong(1)
            result(KHRSwapchain.vkCreateSwapchainKHR(context.device, create, null, output), "create Vulkan editor swapchain")
            handle = output[0]
        }
    }

    override fun close() {
        if (handle != VK10.VK_NULL_HANDLE) KHRSwapchain.vkDestroySwapchainKHR(context.device, handle, null)
        handle = VK10.VK_NULL_HANDLE
    }

    private fun result(
        code: Int,
        operation: String,
    ) {
        check(code == VK10.VK_SUCCESS) { "Could not $operation (VkResult $code)." }
    }
}
