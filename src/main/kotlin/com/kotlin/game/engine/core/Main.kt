package com.kotlin.game.engine.core

import com.kotlin.game.engine.graphics.opengl.OpenGlGraphicsAdapter
import com.kotlin.game.engine.graphics.opengl.OpenGlImGuiBackend
import com.kotlin.game.engine.graphics.opengl.OpenGlWindow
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
private const val EXPORT_PROJECT_ARGUMENT = "--export-project="
private const val PROJECT_ARGUMENT = "--project="

/** Selects the desktop backend and starts the application. */
fun main(args: Array<String>) {
    if (PHYSICS_BENCHMARK_FLAG in args) return PhysicsBenchmark.run()
    if (EDITOR_BENCHMARK_FLAG in args) return EditorBenchmark.run()
    args.firstOrNull { it.startsWith(EXPORT_PROJECT_ARGUMENT) }?.let { export ->
        val source = args.firstOrNull { it.startsWith(PROJECT_ARGUMENT) }?.substringAfter('=')
            ?: throw IllegalArgumentException("--export-project requires --project=<folder>")
        println("Exported playable project to ${ProjectExports.export(ProjectFiles.open(Path.of(source)), Path.of(export.substringAfter('=')))}")
        return
    }

    val settings = LaunchSettings(args)
    OpenGlWindow(WINDOW_TITLE, WINDOW_WIDTH, WINDOW_HEIGHT).use { window ->
        GuiSystem(OpenGlImGuiBackend(window.handle), !settings.gameMode).use { gui ->
            Input(window.handle).use { input ->
                OpenGlGraphicsAdapter().use { graphics ->
                    EngineApplication(settings, args, window, gui, input, graphics).run()
                }
            }
        }
    }
}
