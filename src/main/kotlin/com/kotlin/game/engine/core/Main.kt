package com.kotlin.game.engine.core

import com.kotlin.game.engine.graphics.opengl.OpenGlGraphicsAdapter
import com.kotlin.game.engine.graphics.opengl.OpenGlImGuiBackend
import com.kotlin.game.engine.graphics.opengl.OpenGlWindow
import com.kotlin.game.engine.graphics.vulkan.VulkanProbe
import com.kotlin.game.engine.graphics.vulkan.VulkanEditorAdapter
import com.kotlin.game.engine.graphics.vulkan.VulkanWindow
import com.kotlin.game.engine.gui.GuiSystem
import com.kotlin.game.engine.input.Input
import com.kotlin.game.engine.scene.ProjectExports
import com.kotlin.game.engine.scene.ProjectFiles
import java.nio.file.Path

const val WINDOW_WIDTH = 1920
const val WINDOW_HEIGHT = 1080
private const val WINDOW_TITLE = "Kotlin Engine"
private const val PHYSICS_BENCHMARK_FLAG = "--physics-benchmark"
private const val EDITOR_BENCHMARK_FLAG = "--editor-benchmark"
private const val VULKAN_PROBE_FLAG = "--vulkan-probe"
private const val VULKAN_FLAG = "--vulkan"
private const val OPENGL_FLAG = "--opengl"
private const val VULKAN_RESIZE_SMOKE_FLAG = "--vulkan-resize-smoke"
private const val EXPORT_PROJECT_ARGUMENT = "--export-project="
private const val PROJECT_ARGUMENT = "--project="
private const val WINDOW_ARGUMENT = "--window="
private const val UI_SCALE_ARGUMENT = "--ui-scale="
private val SMOKE_ARGUMENTS = setOf("--smoke-test", "--editor-smoke-test", "--gameplay-smoke-test")

/** Selects the desktop backend and starts the application. */
fun main(args: Array<String>) {
    if (PHYSICS_BENCHMARK_FLAG in args) return PhysicsBenchmark.run()
    if (EDITOR_BENCHMARK_FLAG in args) return EditorBenchmark.run()
    if (VULKAN_PROBE_FLAG in args) return VulkanProbe.run()
    args.firstOrNull { it.startsWith(EXPORT_PROJECT_ARGUMENT) }?.let { export ->
        val source = args.firstOrNull { it.startsWith(PROJECT_ARGUMENT) }?.substringAfter('=')
            ?: throw IllegalArgumentException("--export-project requires --project=<folder>")
        println("Exported playable project to ${ProjectExports.export(ProjectFiles.open(Path.of(source)), Path.of(export.substringAfter('=')))}")
        return
    }

    val settings = LaunchSettings(args)
    val windowSize = args.firstOrNull { it.startsWith(WINDOW_ARGUMENT) }?.substringAfter('=')?.let { size ->
        val dimensions = size.lowercase().split('x')
        require(dimensions.size == 2) { "Window size must be WIDTHxHEIGHT" }
        val width = dimensions[0].toInt()
        val height = dimensions[1].toInt()
        require(width > 0 && height > 0) { "Window dimensions must be positive" }
        width to height
    } ?: (WINDOW_WIDTH to WINDOW_HEIGHT)
    val smokeRun = args.any { it in SMOKE_ARGUMENTS }
    require(VULKAN_FLAG !in args || OPENGL_FLAG !in args) { "Choose either --vulkan or --opengl." }
    val vulkanRequired = VULKAN_FLAG in args
    val useVulkan = vulkanRequired || (OPENGL_FLAG !in args && !settings.gameMode)
    if (useVulkan) require(!settings.gameMode) {
        "Standalone Vulkan game mode is not available yet; launch the Vulkan editor and use Play in its viewport."
    }
    val vulkan = if (useVulkan) openVulkanEditor(windowSize, VULKAN_RESIZE_SMOKE_FLAG in args, vulkanRequired) else null
    if (vulkan != null) {
        val (window, vulkanBackend) = vulkan
        window.use {
            vulkanBackend.use { backend ->
                val uiScale = args.firstOrNull { it.startsWith(UI_SCALE_ARGUMENT) }?.substringAfter('=')?.toFloat()
                    ?: window.contentScale
                GuiSystem(backend, editor = true, uiScale = uiScale).use { gui ->
                    Input(window.handle).use { input ->
                        EngineApplication(settings, args, window, gui, input, backend).run()
                    }
                }
            }
        }
        return
    }
    OpenGlWindow(WINDOW_TITLE, windowSize.first, windowSize.second, vsync = !smokeRun).use { window ->
        val uiScale = args.firstOrNull { it.startsWith(UI_SCALE_ARGUMENT) }?.substringAfter('=')?.toFloat()
            ?: window.contentScale
        GuiSystem(OpenGlImGuiBackend(window.handle), !settings.gameMode, uiScale).use { gui ->
            Input(window.handle).use { input ->
                OpenGlGraphicsAdapter().use { graphics ->
                    EngineApplication(settings, args, window, gui, input, graphics).run()
                }
            }
        }
    }
}

/**
 * Opens the Vulkan window and editor backend.
 *
 * Returns null after printing the reason when Vulkan cannot start and [required] is false, so the caller can
 * fall back to OpenGL; with an explicit `--vulkan` the startup error propagates instead.
 */
private fun openVulkanEditor(
    windowSize: Pair<Int, Int>,
    exerciseResize: Boolean,
    required: Boolean,
): Pair<VulkanWindow, VulkanEditorAdapter>? {
    var window: VulkanWindow? = null
    try {
        val created = VulkanWindow(WINDOW_TITLE, windowSize.first, windowSize.second)
        window = created
        return created to VulkanEditorAdapter(created, exerciseResize)
    } catch (error: VirtualMachineError) {
        throw error
    } catch (error: Throwable) {
        window?.close()
        if (required) throw error
        System.err.println("Vulkan editor unavailable, falling back to OpenGL: ${error.message}")
        return null
    }
}
