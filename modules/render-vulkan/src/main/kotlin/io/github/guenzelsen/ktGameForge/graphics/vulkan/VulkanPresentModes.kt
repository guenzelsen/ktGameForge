package io.github.guenzelsen.ktGameForge.graphics.vulkan

import org.lwjgl.vulkan.KHRSurface

/** Chooses the swapchain present mode for the V-sync setting. */
internal object VulkanPresentModes {
    /**
     * With V-sync off, prefers immediate and then mailbox presentation. FIFO, which every surface must support, is used
     * with V-sync on and as the fallback.
     */
    fun choose(
        available: Set<Int>,
        vsync: Boolean,
    ): Int {
        val preferred =
            if (vsync) emptyList() else listOf(KHRSurface.VK_PRESENT_MODE_IMMEDIATE_KHR, KHRSurface.VK_PRESENT_MODE_MAILBOX_KHR)
        return preferred.firstOrNull { it in available } ?: KHRSurface.VK_PRESENT_MODE_FIFO_KHR
    }
}
