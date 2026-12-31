package io.github.guenzelsen.ktGameForge.diagnostics

import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.assets.ProjectFiles
import io.github.guenzelsen.ktGameForge.graphics.port.GraphicsPort
import io.github.guenzelsen.ktGameForge.gui.EditorSession

/**
 * Long-running editor check, invoked with `--soak-test` together with `--smoke-test` and `--frame-samples`.
 *
 * Every [ACTION_INTERVAL] frames it performs the next action in a cycle of Play, Stop, scene shader reload,
 * and (when the open project has a model) reimport of that model, so GPU resource replacement and retirement
 * run repeatedly while frames are in flight. Memory is reported periodically to expose growth.
 */
class SoakTest(
    private val editor: EditorSession,
    private val assets: AssetManager,
    private val graphics: GraphicsPort,
) {
    private companion object {
        const val ACTION_INTERVAL = 120
        const val MEMORY_REPORT_INTERVAL = 6000
        const val SHADER_RESOURCE_ROOT = "/shaders/"
    }

    private enum class Action { PLAY, STOP, RELOAD_SHADERS, REIMPORT }

    private val model =
        assets.project?.let { project ->
            project.assets.firstOrNull { it.type == ProjectFiles.MODEL }?.let(project::reference)
        }
    private val counts = mutableMapOf<Action, Int>()
    private var next = 0

    /** Runs the scheduled action for [frame]. */
    fun advance(frame: Int) {
        if (frame > 0 && frame % MEMORY_REPORT_INTERVAL == 0) println("Soak frame $frame: ${MemoryReport.current()}")
        if (frame == 0 || frame % ACTION_INTERVAL != 0) return
        val actions = if (model == null) Action.entries - Action.REIMPORT else Action.entries
        val action = actions[next++ % actions.size]
        when (action) {
            Action.PLAY -> editor.play()
            Action.STOP -> editor.stop()
            Action.RELOAD_SHADERS -> {
                val sources = graphics.sceneShaderSources
                check(graphics.reloadShaderSources(Result.success(resource(sources.vertex)), Result.success(resource(sources.fragment)))) {
                    "Soak shader reload failed: ${graphics.shaderError}"
                }
            }
            Action.REIMPORT -> assets.reimport(checkNotNull(model), editor.scene)
        }
        counts.merge(action, 1, Int::plus)
    }

    /** Prints how often each action ran. */
    fun report() = println("Soak actions: " + Action.entries.joinToString { "${it.name.lowercase()}=${counts[it] ?: 0}" })

    private fun resource(name: String): String = checkNotNull(javaClass.getResource(SHADER_RESOURCE_ROOT + name)) { "Missing shader resource: $name" }.readText()
}
