package com.kotlin.game.engine.core

import com.kotlin.game.engine.assets.ProjectFiles
import com.kotlin.game.engine.diagnostics.EditorBenchmark
import com.kotlin.game.engine.diagnostics.PhysicsBenchmark
import com.kotlin.game.engine.gameplay.GameplayModule
import com.kotlin.game.engine.graphics.opengl.OpenGlGraphicsAdapter
import com.kotlin.game.engine.graphics.opengl.OpenGlImGuiBackend
import com.kotlin.game.engine.graphics.opengl.OpenGlWindow
import com.kotlin.game.engine.graphics.vulkan.VulkanEditorAdapter
import com.kotlin.game.engine.graphics.vulkan.VulkanProbe
import com.kotlin.game.engine.graphics.vulkan.VulkanWindow
import com.kotlin.game.engine.gui.GuiSystem
import com.kotlin.game.engine.input.GlfwInput
import com.kotlin.game.engine.persistence.ProjectExports
import java.nio.file.Path

const val WINDOW_WIDTH = 1920
const val WINDOW_HEIGHT = 1080
private const val WINDOW_TITLE = "Kotlin Engine"
private const val PHYSICS_BENCHMARK_FLAG = "--physics-benchmark"
private const val EDITOR_BENCHMARK_FLAG = "--editor-benchmark"
private const val VULKAN_PROBE_FLAG = "--vulkan-probe"
private const val LEGACY_FLAG = "--legacy"
private const val VSYNC_FLAG = "--vsync"
private const val VULKAN_RESIZE_SMOKE_FLAG = "--vulkan-resize-smoke"
private const val EXPORT_PROJECT_ARGUMENT = "--export-project="
private const val PROJECT_ARGUMENT = "--project="
private const val WINDOW_ARGUMENT = "--window="
private const val UI_SCALE_ARGUMENT = "--ui-scale="
private val SMOKE_ARGUMENTS = setOf("--smoke-test", "--editor-smoke-test", "--gameplay-smoke-test")

/** Selects the desktop backend (Vulkan, or OpenGL with `--legacy`) and starts the application. */
fun main(args: Array<String>) {
    // Scene files name behaviors, so they must be registered before any mode loads or exports a scene.
    GameplayModule.register()
    if (PHYSICS_BENCHMARK_FLAG in args) return PhysicsBenchmark.run()
    if (EDITOR_BENCHMARK_FLAG in args) return EditorBenchmark.run()
    if (VULKAN_PROBE_FLAG in args) return VulkanProbe.run()
    args.firstOrNull { it.startsWith(EXPORT_PROJECT_ARGUMENT) }?.let { export ->
        val source =
            args.firstOrNull { it.startsWith(PROJECT_ARGUMENT) }?.substringAfter('=')
                ?: throw IllegalArgumentException("--export-project requires --project=<folder>")
        println(
            "Exported playable project to ${ProjectExports.export(
                ProjectFiles.open(Path.of(source)),
                Path.of(export.substringAfter('=')),
            )}",
        )
        return
    }

    val settings = LaunchSettings(args)
    val windowSize =
        args.firstOrNull { it.startsWith(WINDOW_ARGUMENT) }?.substringAfter('=')?.let { size ->
            val dimensions = size.lowercase().split('x')
            require(dimensions.size == 2) { "Window size must be WIDTHxHEIGHT" }
            val width = dimensions[0].toInt()
            val height = dimensions[1].toInt()
            require(width > 0 && height > 0) { "Window dimensions must be positive" }
            width to height
        } ?: (WINDOW_WIDTH to WINDOW_HEIGHT)
    val smokeRun = args.any { it in SMOKE_ARGUMENTS }
    // Vulkan is the default for editor and game; --legacy selects the OpenGL backend instead.
    val vulkan = if (LEGACY_FLAG !in args) openVulkan(windowSize, VULKAN_RESIZE_SMOKE_FLAG in args) else null
    if (vulkan != null) {
        val (window, vulkanBackend) = vulkan
        window.use {
            vulkanBackend.use { backend ->
                val uiScale =
                    args.firstOrNull { it.startsWith(UI_SCALE_ARGUMENT) }?.substringAfter('=')?.toFloat()
                        ?: window.contentScale
                GuiSystem(backend, editor = !settings.gameMode, uiScale = uiScale).use { gui ->
                    GlfwInput(window.handle).use { input ->
                        EngineApplication(settings, args, window, gui, input, backend).run()
                    }
                }
            }
        }
        return
    }
    // Smoke runs disable V-sync unless --vsync asks for presentation matching Vulkan's FIFO swapchain.
    OpenGlWindow(WINDOW_TITLE, windowSize.first, windowSize.second, vsync = !smokeRun || VSYNC_FLAG in args).use { window ->
        val uiScale =
            args.firstOrNull { it.startsWith(UI_SCALE_ARGUMENT) }?.substringAfter('=')?.toFloat()
                ?: window.contentScale
        GuiSystem(OpenGlImGuiBackend(window.handle), !settings.gameMode, uiScale).use { gui ->
            GlfwInput(window.handle).use { input ->
                OpenGlGraphicsAdapter().use { graphics ->
                    EngineApplication(settings, args, window, gui, input, graphics).run()
                }
            }
        }
    }
}

/**
 * Opens the Vulkan window and the backend shared by the editor and game.
 *
 * Startup errors propagate; OpenGL is only used when `--legacy` is passed.
 */
private fun openVulkan(
    windowSize: Pair<Int, Int>,
    exerciseResize: Boolean,
): Pair<VulkanWindow, VulkanEditorAdapter> {
    val window = VulkanWindow(WINDOW_TITLE, windowSize.first, windowSize.second)
    try {
        return window to VulkanEditorAdapter(window, exerciseResize)
    } catch (error: Throwable) {
        window.close()
        throw error
    }
}
