package com.kotlin.game.engine.core

import com.kotlin.game.engine.audio.AudioPlayer
import com.kotlin.game.engine.core.port.GraphicsPort
import com.kotlin.game.engine.core.port.WindowPort
import com.kotlin.game.engine.graphics.Camera
import com.kotlin.game.engine.gui.EditorSession
import com.kotlin.game.engine.gui.EditorUi
import com.kotlin.game.engine.gui.EditorPreferences
import com.kotlin.game.engine.gui.EditorViewport
import com.kotlin.game.engine.gui.GameplayHud
import com.kotlin.game.engine.gui.GuiSystem
import com.kotlin.game.engine.input.CameraController
import com.kotlin.game.engine.input.Input
import com.kotlin.game.engine.input.InputActions
import com.kotlin.game.engine.input.PlayerController
import com.kotlin.game.engine.scene.AssetManager
import com.kotlin.game.engine.scene.Scene
import com.kotlin.game.engine.scene.SceneFiles
import com.kotlin.game.engine.scene.ScenePersistence
import com.kotlin.game.engine.scene.ProjectFiles
import java.nio.file.Path
import org.joml.Vector3f

/** Runs the editor and game using supplied window, GUI, input, and graphics adapters. */
class EngineApplication(
    private val settings: LaunchSettings,
    private val args: Array<String>,
    private val window: WindowPort,
    private val gui: GuiSystem,
    private val input: Input,
    private val graphics: GraphicsPort,
) {
    private companion object {
        const val SMOKE_TEST_FLAG = "--smoke-test"
        const val EDITOR_SMOKE_TEST_FLAG = "--editor-smoke-test"
        const val GAMEPLAY_SMOKE_TEST_FLAG = "--gameplay-smoke-test"
        const val SOAK_TEST_FLAG = "--soak-test"
        const val SCREENSHOT_FLAG = "--screenshot="
        const val FRAME_SAMPLES_ARGUMENT = "--frame-samples="
        const val SAMPLE_SCENE = "scenes/sample.scene.json"
        const val SMOKE_WARMUP_FRAMES = 10
        const val DEFAULT_FRAME_SAMPLES = 50
        const val MILLISECONDS_PER_SECOND = 1000f
        const val NANOSECONDS_PER_MILLISECOND = 1_000_000.0
    }

    private val audio = AudioPlayer()
    private val preferences = EditorPreferences()
    private val camera = Camera(WINDOW_WIDTH, WINDOW_HEIGHT)
    private val scene = Scene()
    private val assets = AssetManager(graphics)
    private val cameraController = CameraController(camera, input)
    private val playerController = PlayerController(camera, input, scene, InputActions(settings.inputPath))
    private val fixedStepClock = FixedStepClock()
    private val smokeTest = args.any { it in setOf(SMOKE_TEST_FLAG, EDITOR_SMOKE_TEST_FLAG, GAMEPLAY_SMOKE_TEST_FLAG) }
    private val screenshotPath = args.firstOrNull { it.startsWith(SCREENSHOT_FLAG) }?.substringAfter('=')?.let(Path::of)
    private val frameSamples = args.firstOrNull { it.startsWith(FRAME_SAMPLES_ARGUMENT) }?.substringAfter('=')?.toInt()
        ?.also { require(it > 0) { "--frame-samples must be positive" } } ?: DEFAULT_FRAME_SAMPLES
    private val smokeTotalFrames = SMOKE_WARMUP_FRAMES + frameSamples
    /** Captured on the last smoke frame, after every measured frame has been drawn. */
    private val screenshotFrame = smokeTotalFrames - 1
    private val gpuFrames = mutableListOf<Double>()
    private val measuredFrames = mutableListOf<Float>()
    private val physicsFrames = mutableListOf<Double>()
    private val renderTimes = mutableListOf<Double>()
    private lateinit var editorUi: EditorUi
    private var viewport: EditorViewport? = null
    private var editorSmoke: EditorSmokeTest? = null
    private var soak: SoakTest? = null
    private var renderedFrames = 0
    private var previousMode = EditorSession.Mode.EDIT

    /** Loads the scene, runs frames, and releases scene owned resources. */
    fun run() {
        try {
            initialize()
            Time.init()
            while (true) {
                if (window.shouldClose()) {
                    if (smokeTest || settings.gameMode || !editorUi.requestClose()) break
                    window.cancelClose()
                }
                runFrame()
            }
            if (smokeTest) reportSmokeMetrics()
            soak?.report()
        } finally {
            if (!smokeTest && !settings.gameMode) viewport?.let { runCatching { preferences.save(it.camera.position, it.camera.rotation) } }
            audio.close()
            viewport?.close()
            scene.cleanup()
            assets.close()
        }
        if (smokeTest) {
            check(renderedFrames >= smokeTotalFrames) { "Smoke test ended after only $renderedFrames frames" }
            println("Smoke test completed: rendered $renderedFrames frames and shut down cleanly")
        }
    }

    private fun initialize() {
        scene.playSound = audio::play
        if (smokeTest) gui.disableIniPersistence() else if (!settings.gameMode) gui.useLayout(preferences.layoutPath)
        input.setCursorMode(false)
        window.onResize { width, height -> camera.updateProjection(width, height) }
        val project = settings.projectPath?.let(ProjectFiles::open)
        assets.project = project
        if (!smokeTest && !settings.gameMode) project?.let { preferences.openedProject(it.root) }
        val scenePath = settings.scenePath ?: project?.startupScene
        val sceneFile = if (scenePath != null) SceneFiles.read(scenePath) else {
            val path = if (EDITOR_SMOKE_TEST_FLAG in args) SAMPLE_SCENE else settings.startupScene
            val sample = checkNotNull(SceneFiles::class.java.getResourceAsStream("/$path")) { "Missing bundled sample scene" }
                .bufferedReader().use { it.readText() }
            SceneFiles.decode(sample)
        }
        ScenePersistence.apply(scene, sceneFile, assets, refreshPrefabs = true)
        resetPlayer()
        editorUi = EditorUi(scene, assets, scenePath, ::resetPlayer, input, preferences, window::requestClose, gui)
        if (!settings.gameMode) viewport = EditorViewport(editorUi.session, input, graphics, gui).also { view ->
            preferences.data.cameraPosition.takeIf { it.size == 3 }?.let { view.camera.position.set(it[0], it[1], it[2]) }
            preferences.data.cameraRotation.takeIf { it.size == 3 }?.let { view.camera.rotation.set(it[0], it[1], it[2]) }
        }
        if (settings.gameMode) {
            editorUi.session.play()
            input.setCursorMode(true)
        }
        editorSmoke = if (EDITOR_SMOKE_TEST_FLAG in args) EditorSmokeTest(editorUi.session, assets, checkNotNull(viewport)) else null
        if (SOAK_TEST_FLAG in args) {
            require(!settings.gameMode && smokeTest) { "--soak-test runs in the editor together with --smoke-test" }
            soak = SoakTest(editorUi.session, assets, graphics)
        }
        if (GAMEPLAY_SMOKE_TEST_FLAG in args) {
            GameplaySmokeTest.run(editorUi.session, assets, graphics)
            resetPlayer()
        }
        previousMode = editorUi.session.mode
    }

    private fun runFrame() {
        Time.update()
        window.updateTitleWithFPS()
        val frameStart = System.nanoTime()

        editorSmoke?.advance(renderedFrames)
        soak?.advance(renderedFrames)
        gui.update(Time.deltaTime) { editorSmoke?.queueInput(renderedFrames) }
        if (!settings.gameMode) {
            editorUi.render()
            checkNotNull(viewport).render(camera, Time.deltaTime, ::resetPlayer)
        }
        updateSimulation()
        renderFrame()

        if (smokeTest && renderedFrames >= SMOKE_WARMUP_FRAMES) {
            measuredFrames.add(Time.deltaTime * MILLISECONDS_PER_SECOND)
            physicsFrames.add(scene.physicsMilliseconds)
            renderTimes.add((System.nanoTime() - frameStart) / NANOSECONDS_PER_MILLISECOND)
            graphics.gpuMilliseconds?.let(gpuFrames::add)
        }
        input.update()
        window.present()
        window.pollEvents()
        renderedFrames++
        if (smokeTest && renderedFrames >= smokeTotalFrames) window.requestClose()
    }

    private fun updateSimulation() {
        if (input.isEscapeJustPressed()) input.setCursorMode(false)
        if (settings.gameMode && input.isPrimaryMouseButtonJustPressed(gui.capturesMouse())) input.setCursorMode(true)
        val mode = editorUi.session.mode
        if (mode != previousMode) {
            if (mode != EditorSession.Mode.PLAY) audio.stop()
            fixedStepClock.reset()
            previousMode = mode
        }
        if (mode == EditorSession.Mode.PLAY) {
            cameraController.update(!input.isCursorLocked)
            playerController.handleInteraction(!input.isCursorLocked, !input.isCursorLocked)
            fixedStepClock.advance(Time.deltaTime.toDouble()) { step ->
                playerController.update(step, !input.isCursorLocked)
                scene.update(step)
            }
            playerController.syncCamera()
        } else if (editorUi.session.consumeStep()) {
            playerController.update(FixedStepClock.STEP_SECONDS.toFloat(), true)
            scene.update(FixedStepClock.STEP_SECONDS.toFloat())
            playerController.syncCamera()
        }
    }

    private fun renderFrame() {
        val width = gui.framebufferWidth()
        val height = gui.framebufferHeight()
        graphics.beginFrame(width, height)
        if (settings.gameMode) {
            camera.updateProjection(width, height)
            graphics.resetStats()
            graphics.render(scene, camera)
        }
        if (editorUi.session.mode != EditorSession.Mode.EDIT) {
            GameplayHud.render(scene, settings.gameMode, playerController.controlLabels(), playerController.interactionPrompt(), {
                val checkpoint = scene.gameplay.checkpointSpawn
                editorUi.session.stop()
                editorUi.session.play()
                resetPlayer()
                checkpoint?.let {
                    scene.gameplay.restoreCheckpoint(it)
                    playerController.teleport(Vector3f(it[0], it[1], it[2]))
                }
            }, window::requestClose)
            audio.error?.let { gui.showError("Audio", it) }
        }
        gui.render()
        if (smokeTest) {
            graphics.checkError()
            if (renderedFrames == screenshotFrame) screenshotPath?.let { graphics.screenshot(it, width, height) }
        }
    }

    private fun resetPlayer() {
        val spawn = scene.settings.spawn
        camera.rotation.zero()
        playerController.resetSceneState()
        playerController.teleport(Vector3f(spawn[0], spawn[1], spawn[2]))
        audio.stop()
    }

    private fun reportSmokeMetrics() {
        val frames = FrameStatistics.of(measuredFrames.map(Float::toDouble))
        val cpu = FrameStatistics.of(renderTimes)
        println("Measured ${measuredFrames.size} frames after $SMOKE_WARMUP_FRAMES warmups: frame $frames; CPU frame $cpu; physics mean %.3f ms"
            .format(physicsFrames.average()))
        println(if (gpuFrames.isEmpty()) "GPU scene time unavailable" else "GPU scene ${FrameStatistics.of(gpuFrames)} (${gpuFrames.size} samples)")
        println("Scene draws=${graphics.drawCalls}, triangles=${graphics.triangles}, culled=${graphics.culledObjects}, overlap candidates=${scene.collisionPairChecks}")
        println(MemoryReport.current())
        println(graphics.deviceDescription())
    }
}
