package io.github.guenzelsen.ktGameForge.platform.glfw

import org.lwjgl.glfw.GLFW

/** Moves one GLFW window between fullscreen and its previous windowed bounds. */
class GlfwFullscreen(
    private val window: Long,
) {
    private var restore: IntArray? = null

    /**
     * Fills the monitor showing most of the window at its current video mode, or restores the windowed bounds. Wayland
     * does not report window positions, so the primary monitor is used there.
     */
    fun set(enabled: Boolean) {
        val fullscreen = GLFW.glfwGetWindowMonitor(window) != 0L
        if (enabled == fullscreen) return
        if (enabled) {
            val monitor = currentMonitor()
            val mode = GLFW.glfwGetVideoMode(monitor) ?: return
            restore = bounds()
            GLFW.glfwSetWindowMonitor(window, monitor, 0, 0, mode.width(), mode.height(), mode.refreshRate())
        } else {
            val (x, y, width, height) = restore ?: return
            GLFW.glfwSetWindowMonitor(window, 0L, x, y, width, height, GLFW.GLFW_DONT_CARE)
        }
    }

    private fun bounds(): IntArray {
        val x = intArrayOf(0)
        val y = intArrayOf(0)
        val width = intArrayOf(0)
        val height = intArrayOf(0)
        if (GLFW.glfwGetPlatform() != GLFW.GLFW_PLATFORM_WAYLAND) GLFW.glfwGetWindowPos(window, x, y)
        GLFW.glfwGetWindowSize(window, width, height)
        return intArrayOf(x[0], y[0], width[0], height[0])
    }

    private fun currentMonitor(): Long {
        val primary = GLFW.glfwGetPrimaryMonitor()
        if (GLFW.glfwGetPlatform() == GLFW.GLFW_PLATFORM_WAYLAND) return primary
        val monitors = GLFW.glfwGetMonitors() ?: return primary
        val (left, top, width, height) = bounds()
        val x = intArrayOf(0)
        val y = intArrayOf(0)
        val overlaps =
            (0 until monitors.limit()).map { monitors[it] }.associateWith { monitor ->
                val mode = GLFW.glfwGetVideoMode(monitor) ?: return@associateWith 0
                GLFW.glfwGetMonitorPos(monitor, x, y)
                val horizontal = minOf(left + width, x[0] + mode.width()) - maxOf(left, x[0])
                val vertical = minOf(top + height, y[0] + mode.height()) - maxOf(top, y[0])
                horizontal.coerceAtLeast(0) * vertical.coerceAtLeast(0)
            }
        return overlaps.filterValues { it > 0 }.maxByOrNull { it.value }?.key ?: primary
    }
}
