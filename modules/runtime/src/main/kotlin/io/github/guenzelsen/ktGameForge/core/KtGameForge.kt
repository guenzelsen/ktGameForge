package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.assets.ProjectFiles
import io.github.guenzelsen.ktGameForge.diagnostics.EditorBenchmark
import io.github.guenzelsen.ktGameForge.diagnostics.PhysicsBenchmark
import io.github.guenzelsen.ktGameForge.gameplay.GameplayModule
import io.github.guenzelsen.ktGameForge.graphics.opengl.OpenGlGraphicsAdapter
import io.github.guenzelsen.ktGameForge.graphics.opengl.OpenGlImGuiBackend
import io.github.guenzelsen.ktGameForge.graphics.opengl.OpenGlWindow
import io.github.guenzelsen.ktGameForge.graphics.vulkan.VulkanEditorAdapter
import io.github.guenzelsen.ktGameForge.graphics.vulkan.VulkanProbe
import io.github.guenzelsen.ktGameForge.graphics.vulkan.VulkanWindow
import io.github.guenzelsen.ktGameForge.gui.GuiSystem
import io.github.guenzelsen.ktGameForge.input.GlfwInput
import io.github.guenzelsen.ktGameForge.persistence.ProjectExports
import java.nio.file.Path

/** The entry point of the engine and of every game built on it. */
object KtGameForge {
    private const val PHYSICS_BENCHMARK_FLAG = "--physics-benchmark"
    private const val EDITOR_BENCHMARK_FLAG = "--editor-benchmark"
    private const val VULKAN_PROBE_FLAG = "--vulkan-probe"
    private const val LEGACY_FLAG = "--legacy"
    private const val VULKAN_RESIZE_SMOKE_FLAG = "--vulkan-resize-smoke"
    private const val EXPORT_PROJECT_ARGUMENT = "--export-project="
    private const val PROJECT_ARGUMENT = "--project="
    private const val WINDOW_ARGUMENT = "--window="
    private const val UI_SCALE_ARGUMENT = "--ui-scale="

    /**
     * Runs the editor, the game, or the tool that [args] ask for, with what the game's annotations declare
     * and what [configure] adds. Uses Vulkan, or OpenGL with `--legacy`.
     */
    fun run(
        args: Array<String>,
        configure: GameBuilder.() -> Unit = {},
    ) {
        val game =
            GameBuilder()
                .apply {
                    GeneratedGameModule.find()?.let(::include)
                    configure()
                }.build()
        // Scene files name behaviors, so they must be registered before any mode loads or exports a scene.
        GameplayModule.register()
        game.register()
        if (PHYSICS_BENCHMARK_FLAG in args) return PhysicsBenchmark.run(game)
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
                            EngineApplication(settings, args, window, gui, input, backend, game).run()
                        }
                    }
                }
            }
            return
        }
        OpenGlWindow(WINDOW_TITLE, windowSize.first, windowSize.second).use { window ->
            val uiScale =
                args.firstOrNull { it.startsWith(UI_SCALE_ARGUMENT) }?.substringAfter('=')?.toFloat()
                    ?: window.contentScale
            GuiSystem(OpenGlImGuiBackend(window.handle), !settings.gameMode, uiScale).use { gui ->
                GlfwInput(window.handle).use { input ->
                    OpenGlGraphicsAdapter().use { graphics ->
                        EngineApplication(settings, args, window, gui, input, graphics, game).run()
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
}
