package io.github.guenzelsen.ktGameForge.graphics.vulkan

import org.lwjgl.vulkan.KHRSurface.VK_PRESENT_MODE_FIFO_KHR
import org.lwjgl.vulkan.KHRSurface.VK_PRESENT_MODE_IMMEDIATE_KHR
import org.lwjgl.vulkan.KHRSurface.VK_PRESENT_MODE_MAILBOX_KHR
import kotlin.test.Test
import kotlin.test.assertEquals

class VulkanPresentModesTest {
    private val all = setOf(VK_PRESENT_MODE_FIFO_KHR, VK_PRESENT_MODE_MAILBOX_KHR, VK_PRESENT_MODE_IMMEDIATE_KHR)

    @Test
    fun vsyncUsesFifo() {
        assertEquals(VK_PRESENT_MODE_FIFO_KHR, VulkanPresentModes.choose(all, vsync = true))
    }

    @Test
    fun withoutVsyncTheFastestAvailableModeWinsAndFifoIsTheFallback() {
        assertEquals(VK_PRESENT_MODE_IMMEDIATE_KHR, VulkanPresentModes.choose(all, vsync = false))
        assertEquals(VK_PRESENT_MODE_MAILBOX_KHR, VulkanPresentModes.choose(all - VK_PRESENT_MODE_IMMEDIATE_KHR, vsync = false))
        assertEquals(VK_PRESENT_MODE_FIFO_KHR, VulkanPresentModes.choose(setOf(VK_PRESENT_MODE_FIFO_KHR), vsync = false))
    }
}
