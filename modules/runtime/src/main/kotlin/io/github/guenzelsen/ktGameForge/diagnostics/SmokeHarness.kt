package io.github.guenzelsen.ktGameForge.diagnostics

import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.core.Simulation
import io.github.guenzelsen.ktGameForge.graphics.port.GraphicsPort
import io.github.guenzelsen.ktGameForge.gui.EditorSession
import io.github.guenzelsen.ktGameForge.gui.EditorViewport
import io.github.guenzelsen.ktGameForge.scene.Scene
import java.nio.file.Path

/**
 * Drives the bounded desktop checks (`--smoke-test`, `--editor-smoke-test`, `--gameplay-smoke-test`, `--soak-test`):
 * scripted editor actions, frame measurements, a final screenshot, and the metric report. The application loop
 * calls its hooks and otherwise knows nothing about diagnostics.
 */
class SmokeHarness(
    private val args: Array<String>,
    private val scene: Scene,
    private val graphics: GraphicsPort,
) {
    companion object {
        const val EDITOR_SMOKE_TEST_FLAG = "--editor-smoke-test"
        private const val SMOKE_TEST_FLAG = "--smoke-test"
        private const val GAMEPLAY_SMOKE_TEST_FLAG = "--gameplay-smoke-test"
        private const val SOAK_TEST_FLAG = "--soak-test"
        private const val SCREENSHOT_FLAG = "--screenshot="
        private const val FRAME_SAMPLES_ARGUMENT = "--frame-samples="
        private const val SMOKE_WARMUP_FRAMES = 10
        private const val DEFAULT_FRAME_SAMPLES = 50
        private const val MILLISECONDS_PER_SECOND = 1000f
        private const val NANOSECONDS_PER_MILLISECOND = 1_000_000.0
        private val SMOKE_FLAGS = setOf(SMOKE_TEST_FLAG, EDITOR_SMOKE_TEST_FLAG, GAMEPLAY_SMOKE_TEST_FLAG)

        /** Whether [args] ask for any check, including a soak test that lacks its smoke flag. */
        fun requested(args: Array<String>): Boolean = args.any { it in SMOKE_FLAGS || it == SOAK_TEST_FLAG }
    }

    /** True when any smoke flag was passed. */
    val enabled = args.any { it in SMOKE_FLAGS }

    private val screenshotPath = args.firstOrNull { it.startsWith(SCREENSHOT_FLAG) }?.substringAfter('=')?.let(Path::of)
    private val frameSamples =
        args
            .firstOrNull { it.startsWith(FRAME_SAMPLES_ARGUMENT) }
            ?.substringAfter('=')
            ?.toInt()
            ?.also { require(it > 0) { "--frame-samples must be positive" } } ?: DEFAULT_FRAME_SAMPLES
    private val totalFrames = SMOKE_WARMUP_FRAMES + frameSamples

    /** Captured on the last smoke frame, after every measured frame has been drawn. */
    private val screenshotFrame = totalFrames - 1
    private val gpuFrames = mutableListOf<Double>()
    private val measuredFrames = mutableListOf<Float>()
    private val physicsFrames = mutableListOf<Double>()
    private val renderTimes = mutableListOf<Double>()
    private var editorSmoke: EditorSmokeTest? = null
    private var soak: SoakTest? = null
    private var renderedFrames = 0
    private var frameStart = 0L

    /** Whether the scripted editor check needs its own sample scene. */
    val usesSampleScene = EDITOR_SMOKE_TEST_FLAG in args

    /** Checks that the flags fit the running mode. */
    fun validate(gameMode: Boolean) {
        if (SOAK_TEST_FLAG in args) require(!gameMode && enabled) { "--soak-test runs in the editor together with --smoke-test" }
    }

    /** Prepares the checks once the scene is loaded; [viewport] is null in game mode. */
    fun start(
        session: EditorSession,
        assets: AssetManager,
        viewport: EditorViewport?,
        simulation: Simulation,
        resetPlayer: () -> Unit,
    ) {
        editorSmoke = if (EDITOR_SMOKE_TEST_FLAG in args) EditorSmokeTest(session, assets, checkNotNull(viewport)) else null
        if (SOAK_TEST_FLAG in args) soak = SoakTest(session, assets, graphics)
        if (GAMEPLAY_SMOKE_TEST_FLAG in args) {
            GameplaySmokeTest.run(session, assets, graphics, simulation)
            resetPlayer()
        }
    }

    /** Runs scripted actions at the start of a frame. */
    fun beginFrame() {
        frameStart = System.nanoTime()
        editorSmoke?.advance(renderedFrames)
        soak?.advance(renderedFrames)
    }

    /** Queues scripted input for the ImGui frame. */
    fun queueInput() {
        editorSmoke?.queueInput(renderedFrames)
    }

    /** Checks the graphics API and captures the requested screenshot after the frame was drawn. */
    fun afterRender(
        width: Int,
        height: Int,
    ) {
        if (!enabled) return
        graphics.checkError()
        if (renderedFrames == screenshotFrame) screenshotPath?.let { graphics.screenshot(it, width, height) }
    }

    /** Records the frame's timings; returns true once enough frames ran and the window should close. */
    fun endFrame(deltaTime: Float): Boolean {
        if (enabled && renderedFrames >= SMOKE_WARMUP_FRAMES) {
            measuredFrames.add(deltaTime * MILLISECONDS_PER_SECOND)
            physicsFrames.add(scene.stats.stepMilliseconds)
            renderTimes.add((System.nanoTime() - frameStart) / NANOSECONDS_PER_MILLISECOND)
            graphics.gpuMilliseconds?.let(gpuFrames::add)
        }
        renderedFrames++
        return enabled && renderedFrames >= totalFrames
    }

    /** Prints the metrics while the scene and renderer are still alive. */
    fun report() {
        if (!enabled) return
        reportMetrics()
        soak?.report()
    }

    /** Verifies the run was long enough; call after shutdown. */
    fun verify() {
        if (!enabled) return
        check(renderedFrames >= totalFrames) { "Smoke test ended after only $renderedFrames frames" }
        println("Smoke test completed: rendered $renderedFrames frames and shut down cleanly")
    }

    private fun reportMetrics() {
        val frames = FrameStatistics.of(measuredFrames.map(Float::toDouble))
        val cpu = FrameStatistics.of(renderTimes)
        println(
            "Measured ${measuredFrames.size} frames after $SMOKE_WARMUP_FRAMES warmups: frame $frames; CPU frame $cpu; physics mean %.3f ms"
                .format(physicsFrames.average()),
        )
        println(
            if (gpuFrames.isEmpty()) {
                "GPU scene time unavailable"
            } else {
                "GPU scene ${FrameStatistics.of(
                    gpuFrames,
                )} (${gpuFrames.size} samples)"
            },
        )
        println(
            "Scene draws=${graphics.drawCalls}, triangles=${graphics.triangles}, culled=${graphics.culledObjects}, overlap candidates=${scene.stats.collisionPairChecks}",
        )
        println(MemoryReport.current())
        println(graphics.deviceDescription())
    }
}
