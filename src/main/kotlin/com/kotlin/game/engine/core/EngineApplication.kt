package com.kotlin.game.engine.core

import com.kotlin.game.engine.assets.AssetManager
import com.kotlin.game.engine.assets.ProjectFiles
import com.kotlin.game.engine.audio.WavAudioPlayer
import com.kotlin.game.engine.audio.api.AudioOutput
import com.kotlin.game.engine.audio.api.SoundRequested
import com.kotlin.game.engine.controls.CameraController
import com.kotlin.game.engine.controls.InputActions
import com.kotlin.game.engine.controls.PlayerControlSystem
import com.kotlin.game.engine.controls.PlayerController
import com.kotlin.game.engine.diagnostics.SmokeHarness
import com.kotlin.game.engine.document.SceneFiles
import com.kotlin.game.engine.gameplay.GameplayHud
import com.kotlin.game.engine.gameplay.api.GameplayStatus
import com.kotlin.game.engine.graphics.port.GraphicsPort
import com.kotlin.game.engine.gui.EditorPreferences
import com.kotlin.game.engine.gui.GuiSystem
import com.kotlin.game.engine.input.api.InputState
import com.kotlin.game.engine.kernel.FixedStepClock
import com.kotlin.game.engine.kernel.RunMode
import com.kotlin.game.engine.kernel.Time
import com.kotlin.game.engine.math.Camera
import com.kotlin.game.engine.persistence.ScenePersistence
import com.kotlin.game.engine.platform.api.WindowPort
import com.kotlin.game.engine.scene.Scene
import org.joml.Vector3f

/**
 * The frame loop: it owns the scene, the simulation, and the adapters, and delegates everything mode specific to a
 * [Frontend] and everything diagnostic to the [SmokeHarness].
 */
class EngineApplication(
    private val settings: LaunchSettings,
    args: Array<String>,
    private val window: WindowPort,
    private val gui: GuiSystem,
    private val input: InputState,
    private val graphics: GraphicsPort,
) {
    private companion object {
        const val SAMPLE_SCENE = "scenes/sample.scene.json"
    }

    private val audio: AudioOutput = WavAudioPlayer()
    private val preferences = EditorPreferences()
    private val camera = Camera(WINDOW_WIDTH, WINDOW_HEIGHT)
    private val scene = Scene()
    private val simulation = Simulation(scene)
    private val assets = AssetManager(graphics)
    private val cameraController = CameraController(camera, input)
    private val playerController = PlayerController(camera, input, scene, InputActions(settings.inputPath))
    private val playerControl = PlayerControlSystem(playerController, input).also(simulation::install)
    private val fixedStepClock = FixedStepClock()
    private val smoke = SmokeHarness(args, scene, graphics)
    private lateinit var frontend: Frontend
    private var previousMode = RunMode.EDIT

    /** Loads the scene, runs frames, and releases scene owned resources. */
    fun run() {
        try {
            initialize()
            Time.init()
            while (true) {
                if (window.shouldClose()) {
                    if (smoke.enabled || frontend.allowClose()) break
                    window.cancelClose()
                }
                runFrame()
            }
            smoke.report()
        } finally {
            if (!smoke.enabled && ::frontend.isInitialized) frontend.saveState()
            audio.close()
            if (::frontend.isInitialized) frontend.close()
            scene.cleanup()
            assets.close()
        }
        smoke.verify()
    }

    private fun initialize() {
        smoke.validate(settings.gameMode)
        scene.events.subscribe<SoundRequested> { audio.play(it.path) }
        if (smoke.enabled) gui.disableIniPersistence() else if (!settings.gameMode) gui.useLayout(preferences.layoutPath)
        input.setCursorMode(false)
        window.onResize { width, height -> camera.updateProjection(width, height) }
        val project = settings.projectPath?.let(ProjectFiles::open)
        assets.project = project
        if (!smoke.enabled && !settings.gameMode) project?.let { preferences.openedProject(it.root) }
        val scenePath = settings.scenePath ?: project?.startupScene
        val sceneFile = if (scenePath != null) SceneFiles.read(scenePath) else {
            val path = if (smoke.usesSampleScene) SAMPLE_SCENE else settings.startupScene
            val sample = checkNotNull(SceneFiles::class.java.getResourceAsStream("/$path")) { "Missing bundled sample scene" }
                .bufferedReader().use { it.readText() }
            SceneFiles.decode(sample)
        }
        ScenePersistence.apply(scene, sceneFile, assets, refreshPrefabs = true)
        resetPlayer()
        frontend = if (settings.gameMode) {
            GameFrontend(scene, assets, camera, graphics, gui, input, ::resetPlayer)
        } else {
            EditorFrontend(scene, assets, scenePath, preferences, camera, graphics, gui, input, !smoke.enabled,
                ::resetPlayer, window::requestClose, ::resetPlayer)
        }
        frontend.start()
        smoke.start(frontend.session, assets, (frontend as? EditorFrontend)?.viewport, simulation, ::resetPlayer)
        previousMode = frontend.session.mode
    }

    private fun runFrame() {
        Time.update()
        window.updateTitleWithFPS()
        smoke.beginFrame()
        gui.update(Time.deltaTime) { smoke.queueInput() }
        frontend.drawUi(Time.deltaTime)
        updateSimulation()
        renderFrame()
        val finished = smoke.endFrame(Time.deltaTime)
        input.update()
        window.present()
        window.pollEvents()
        if (finished) window.requestClose()
    }

    private fun updateSimulation() {
        if (input.isEscapeJustPressed()) input.setCursorMode(false)
        frontend.handleCursorCapture()
        val session = frontend.session
        val mode = session.mode
        if (mode != previousMode) {
            if (mode != RunMode.PLAY) audio.stop()
            fixedStepClock.reset()
            previousMode = mode
        }
        if (mode == RunMode.PLAY) {
            cameraController.update(!input.isCursorLocked)
            playerController.handleInteraction(!input.isCursorLocked, !input.isCursorLocked)
            playerControl.enabled = true
            fixedStepClock.advance(Time.deltaTime.toDouble(), simulation::step)
        } else if (session.consumeStep()) {
            playerControl.enabled = false
            simulation.step(FixedStepClock.STEP_SECONDS.toFloat())
        }
    }

    private fun renderFrame() {
        val width = gui.framebufferWidth()
        val height = gui.framebufferHeight()
        graphics.beginFrame(width, height)
        frontend.drawWorld(width, height)
        if (frontend.session.mode != RunMode.EDIT) drawHud()
        gui.render()
        smoke.afterRender(width, height)
    }

    private fun drawHud() {
        val status = scene.services.require<GameplayStatus>()
        GameplayHud.render(status, frontend.isGame, playerController.controlLabels(), playerController.interactionPrompt(), {
            val checkpoint = status.checkpointSpawn
            frontend.session.stop()
            frontend.session.play()
            resetPlayer()
            checkpoint?.let {
                status.restoreCheckpoint(it)
                playerController.teleport(Vector3f(it[0], it[1], it[2]))
            }
        }, window::requestClose)
        audio.error?.let { gui.showError("Audio", it) }
    }

    private fun resetPlayer() {
        val spawn = scene.settings.spawn
        camera.rotation.zero()
        playerController.resetSceneState()
        playerController.teleport(Vector3f(spawn[0], spawn[1], spawn[2]))
        audio.stop()
    }
}
