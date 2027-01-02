package io.github.guenzelsen.ktGameForge.core

import imgui.ImGui
import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.assets.Project
import io.github.guenzelsen.ktGameForge.assets.ProjectFiles
import io.github.guenzelsen.ktGameForge.audio.OpenAlAudioOutput
import io.github.guenzelsen.ktGameForge.audio.api.AudioOutput
import io.github.guenzelsen.ktGameForge.audio.api.SoundRequested
import io.github.guenzelsen.ktGameForge.controls.CameraController
import io.github.guenzelsen.ktGameForge.controls.GameActions
import io.github.guenzelsen.ktGameForge.controls.InputActions
import io.github.guenzelsen.ktGameForge.controls.PlayerControlSystem
import io.github.guenzelsen.ktGameForge.controls.PlayerController
import io.github.guenzelsen.ktGameForge.diagnostics.SmokeHarness
import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.gameplay.GameFlow
import io.github.guenzelsen.ktGameForge.gameplay.GameMenuActions
import io.github.guenzelsen.ktGameForge.gameplay.GameMenuState
import io.github.guenzelsen.ktGameForge.gameplay.GameMenus
import io.github.guenzelsen.ktGameForge.gameplay.GameScreen
import io.github.guenzelsen.ktGameForge.gameplay.GameplayHud
import io.github.guenzelsen.ktGameForge.gameplay.SettingsMenu
import io.github.guenzelsen.ktGameForge.gameplay.api.GameplayStatus
import io.github.guenzelsen.ktGameForge.graphics.port.GraphicsPort
import io.github.guenzelsen.ktGameForge.gui.EditorPreferences
import io.github.guenzelsen.ktGameForge.gui.GuiSystem
import io.github.guenzelsen.ktGameForge.input.api.ActionInput
import io.github.guenzelsen.ktGameForge.input.api.GamepadButton
import io.github.guenzelsen.ktGameForge.input.api.InputState
import io.github.guenzelsen.ktGameForge.kernel.FixedStepClock
import io.github.guenzelsen.ktGameForge.kernel.RunMode
import io.github.guenzelsen.ktGameForge.kernel.Time
import io.github.guenzelsen.ktGameForge.math.Camera
import io.github.guenzelsen.ktGameForge.persistence.GameSaves
import io.github.guenzelsen.ktGameForge.persistence.ScenePersistence
import io.github.guenzelsen.ktGameForge.persistence.UserSettings
import io.github.guenzelsen.ktGameForge.persistence.UserSettingsStore
import io.github.guenzelsen.ktGameForge.platform.api.WindowPort
import io.github.guenzelsen.ktGameForge.scene.GameModule
import io.github.guenzelsen.ktGameForge.scene.Scene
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
    game: GameModule,
) {
    private companion object {
        const val SAMPLE_SCENE = "scenes/sample.scene.json"
    }

    private val preferences = EditorPreferences()
    private val camera = Camera(WINDOW_WIDTH, WINDOW_HEIGHT)
    private val scene = Scene()
    private val inputActions = InputActions(settings.inputPath, game.inputActions.values)

    // Registered before the simulation, whose systems may already look for it while they are created.
    private val gameActions = GameActions(game.inputActions, inputActions, input).also { scene.services.register<ActionInput>(it) }
    private val simulation = Simulation(scene, game)
    private val assets = AssetManager(graphics)
    private val audio: AudioOutput = OpenAlAudioOutput(assets::file)
    private val sceneAudio = SceneAudio(scene, audio)
    private val cameraController = CameraController(camera, input)
    private val playerController = PlayerController(camera, input, scene, inputActions)
    private val playerControl = PlayerControlSystem(playerController, input).also(simulation::install)
    private val fixedStepClock = FixedStepClock()
    private val smoke = SmokeHarness(args, scene, graphics)

    private var shownSettingsNotice: String? = null

    // Smoke runs use neither the player's settings nor V-sync, which would cap the measured frame times.
    private val settingsController =
        SettingsController(
            SettingsSession(
                if (smoke.enabled) null else UserSettingsStore(preferences.settingsPath),
                UserSettings(vsync = !smoke.enabled),
                settings::override,
            ),
            inputActions,
            input,
            audio,
            window,
            camera,
            graphics,
            fullscreenAllowed = settings.gameMode,
        )

    /** Whether a menu widget was being edited, in which case Escape or B ends the edit instead of leaving. */
    private var menuEditing = false

    /** Smoke runs skip the title screen so the scripted checks start in the world. */
    private val flow = GameFlow(if (smoke.enabled) GameScreen.PLAYING else GameScreen.TITLE)
    private lateinit var frontend: Frontend
    private lateinit var director: GameDirector
    private var previousMode = RunMode.EDIT
    private var readyAnnounced = false

    /**
     * Loads the scene, runs frames, and releases scene owned resources.
     *
     * @throws ProjectStartException if the project or its scene cannot be loaded.
     */
    fun run(): SessionEnd {
        try {
            try {
                initialize()
            } catch (error: Exception) {
                throw ProjectStartException(error)
            }
            Time.init()
            while (true) {
                if (window.shouldClose()) {
                    if (smoke.enabled || frontend.allowClose()) break
                    window.cancelClose()
                }
                runFrame()
                announceReadyEditor()
            }
            if (settings.gameMode) director.close(levelCompleted())
            smoke.report()
        } finally {
            settingsController.close()
            if (!smoke.enabled && ::frontend.isInitialized) frontend.saveState()
            audio.close()
            if (::frontend.isInitialized) frontend.close()
            scene.cleanup()
            assets.close()
        }
        smoke.verify()
        return if ((frontend as? EditorFrontend)?.overviewRequested == true) SessionEnd.OVERVIEW else SessionEnd.QUIT
    }

    /** Tells a project overview that started this process that its window can go. */
    private fun announceReadyEditor() {
        if (readyAnnounced || smoke.enabled || settings.gameMode) return
        println(GameProcess.EDITOR_READY)
        readyAnnounced = true
    }

    private fun initialize() {
        smoke.validate(settings.gameMode)
        gui.dockSpace = !settings.gameMode
        scene.events.subscribe<SoundRequested> { audio.play(it.sound) }
        if (smoke.enabled) {
            gui.disableIniPersistence()
        } else if (!settings.gameMode) {
            gui.useLayout(preferences.layoutPath)
        }
        input.setCursorMode(false)
        settingsController.apply()
        window.onResize { width, height -> camera.updateProjection(width, height) }
        val project = settings.projectPath?.let(ProjectFiles::open)
        assets.project = project
        // The game plays the project's levels in order unless one scene was asked for.
        val levels = project?.takeIf { settings.gameMode && settings.scenePath == null }?.levels.orEmpty()
        val scenePath = settings.scenePath ?: project?.startupScene
        val sceneFile =
            if (scenePath != null) {
                SceneFiles.read(scenePath)
            } else {
                val path = if (smoke.usesSampleScene) SAMPLE_SCENE else settings.startupScene
                val sample =
                    checkNotNull(SceneFiles::class.java.getResourceAsStream("/$path")) { "Missing bundled sample scene" }
                        .bufferedReader()
                        .use { it.readText() }
                SceneFiles.decode(sample)
            }
        ScenePersistence.apply(scene, sceneFile, assets, refreshPrefabs = true)
        resetPlayer()
        frontend =
            if (settings.gameMode) {
                GameFrontend(scene, assets, camera, graphics, gui, input, ::resetPlayer)
            } else {
                EditorFrontend(
                    scene,
                    assets,
                    scenePath,
                    preferences,
                    camera,
                    graphics,
                    gui,
                    input,
                    !smoke.enabled,
                    ::resetPlayer,
                    window::requestClose,
                    ::resetPlayer,
                    audio,
                )
            }
        frontend.start()
        if (!smoke.enabled && !settings.gameMode) project?.let(::listProject)
        director = createDirector(project, levels)
        if (settings.gameMode && flow.running) input.setCursorMode(true)
        smoke.start(frontend.session, assets, (frontend as? EditorFrontend)?.viewport, simulation, ::resetPlayer)
        previousMode = frontend.session.mode
    }

    /** Puts the project at the top of the overview. The editor also works when that cannot be saved. */
    private fun listProject(project: Project) {
        runCatching { preferences.openedProject(project.root) }
            .onFailure { frontend.showSettingsNotice("The project list could not be saved: ${it.message}") }
    }

    private fun createDirector(
        project: Project?,
        levels: List<String>,
    ): GameDirector {
        val switcher = LevelSwitcher(frontend.session, scene, assets, ::resetPlayer)
        // Smoke runs and the editor never read or write the player's saves.
        val saves = if (settings.gameMode && !smoke.enabled) GameSaves(preferences.savesDirectory) else null
        return GameDirector(
            flow,
            levels,
            saves,
            project?.id,
            loadLevel = { level ->
                switcher.load(checkNotNull(project).resolve(level))
                fixedStepClock.reset()
            },
            restartScene = {
                frontend.session.stop()
                frontend.session.play()
                resetPlayer()
                fixedStepClock.reset()
            },
            status = { scene.services.require<GameplayStatus>() },
            teleport = { playerController.teleport(Vector3f(it[0], it[1], it[2])) },
        )
    }

    private fun runFrame() {
        Time.update()
        // Read every frame: the editor can open another project or change this one.
        input.gamepadEnabled = assets.project?.gamepad != false
        input.poll()
        applyPendingChange()
        settingsController.apply()
        passOnSettingsNotice()
        window.updateTitleWithFPS()
        smoke.beginFrame()
        gui.gamepadNavigation = settings.gameMode && !flow.running
        gui.keyboardNavigation = !input.isCursorLocked
        gui.update(Time.deltaTime) {
            gui.feedGamepad(input)
            smoke.queueInput()
        }
        frontend.drawUi(Time.deltaTime)
        updateSimulation()
        updateSound()
        renderFrame()
        val finished = smoke.endFrame(Time.deltaTime)
        input.update()
        window.present()
        window.pollEvents()
        if (finished) window.requestClose()
    }

    /** Hands each new settings notice to the frontend once, so the user can still clear it in the editor. */
    private fun passOnSettingsNotice() {
        val notice = settingsController.notice
        if (notice != null && notice != shownSettingsNotice) frontend.showSettingsNotice(notice)
        shownSettingsNotice = notice
    }

    private fun updateSimulation() {
        if (settings.gameMode) {
            updateGameFlow()
        } else if (input.isEscapeJustPressed()) {
            input.setCursorMode(false)
        }
        if (!settings.gameMode || flow.running) frontend.handleCursorCapture()
        val session = frontend.session
        val mode = session.mode
        if (mode != previousMode) {
            // A paused editor scene falls silent apart from its music, and Play starts without previewed sounds.
            audio.stopEffects()
            fixedStepClock.reset()
            previousMode = mode
        }
        val playing = mode == RunMode.PLAY && (!settings.gameMode || flow.running)
        gameActions.beginFrame(active = playing && input.isCursorLocked)
        if (settings.gameMode && !flow.running) {
            playerControl.enabled = false
        } else if (mode == RunMode.PLAY) {
            cameraController.update(!input.isCursorLocked, Time.deltaTime)
            playerController.handleInteraction(!input.isCursorLocked, !input.isCursorLocked)
            playerControl.enabled = true
            fixedStepClock.advance(Time.deltaTime.toDouble()) { step ->
                gameActions.beginStep()
                simulation.step(step)
            }
        } else if (session.consumeStep()) {
            playerControl.enabled = false
            simulation.step(FixedStepClock.STEP_SECONDS.toFloat())
        }
    }

    /** Music, sound sources and the listener, after the world has moved. */
    private fun updateSound() {
        val mode = frontend.session.mode
        sceneAudio.update(
            editing = mode == RunMode.EDIT,
            running = mode == RunMode.PLAY && (!settings.gameMode || flow.running),
            camera = camera,
            ringOut = flow.screen == GameScreen.LEVEL_COMPLETE || flow.screen == GameScreen.COMPLETE,
        )
    }

    /** Runs a level change or restart requested from a menu during the previous frame. */
    private fun applyPendingChange() {
        val before = flow.screen
        director.applyPending()
        if (settings.gameMode && flow.screen != before) followScreen()
    }

    /** Applies Escape and puzzle completion to the game screens. */
    private fun updateGameFlow() {
        val before = flow.screen
        val escape = input.isEscapeJustPressed()
        val start = input.isGamepadJustPressed(GamepadButton.START)
        // B goes back from menus, but never pauses the running game.
        val backButton = !flow.running && input.isGamepadJustPressed(GamepadButton.B)
        val capturing = settingsController.updateCapture(cancel = escape || backButton)
        val back = !capturing && !menuEditing && (escape || start || backButton)
        director.update(back, levelCompleted())
        if (flow.screen != before) followScreen()
    }

    private fun levelCompleted() = frontend.session.mode == RunMode.PLAY && scene.services.require<GameplayStatus>().completed

    /** Keeps the cursor, the settings file and the jump button in step with the current screen. */
    private fun followScreen() {
        input.setCursorMode(flow.running)
        if (flow.screen != GameScreen.SETTINGS) settingsController.close()
        if (flow.running) playerController.blockJumpUntilReleased()
    }

    private fun renderFrame() {
        val width = gui.framebufferWidth()
        val height = gui.framebufferHeight()
        graphics.beginFrame(width, height)
        frontend.drawWorld(width, height)
        if (frontend.session.mode != RunMode.EDIT) {
            if (!settings.gameMode || flow.running) drawHud()
            if (settings.gameMode) drawGameMenus()
        }
        menuEditing = settings.gameMode && !flow.running && ImGui.isAnyItemActive()
        gui.render()
        smoke.afterRender(width, height)
    }

    private fun drawHud() {
        val status = scene.services.require<GameplayStatus>()
        GameplayHud.render(
            status,
            frontend.isGame,
            playerController.controlLabels(),
            playerController.interactionPrompt(),
            director.notice,
            director::restartCheckpoint,
            window::requestClose,
        )
        audio.error?.let { gui.showError("Audio", it) }
    }

    private fun drawGameMenus() {
        if (flow.screen == GameScreen.SETTINGS) {
            SettingsMenu.render(
                settingsController.menuState(),
                settingsController.menuActions {
                    flow.closeSettings()
                    followScreen()
                },
            )
            return
        }
        val status = scene.services.require<GameplayStatus>()
        GameMenus.render(
            GameMenuState(
                flow.screen,
                assets.project?.title ?: WINDOW_TITLE,
                playerController.controlLabels(),
                scene.settings.completionText,
                status.checkpointSpawn != null,
                director.hasSave,
                listOfNotNull(director.notice, settingsController.notice).joinToString("\n").ifEmpty { null },
            ),
            GameMenuActions(
                continueGame = director::continueGame,
                newGame = director::newGame,
                confirmNewGame = director::startNewGame,
                cancelNewGame = director::cancelNewGame,
                resume = {
                    director.resume()
                    followScreen()
                },
                nextLevel = director::nextLevel,
                restartCheckpoint = director::restartCheckpoint,
                restartLevel = director::restartLevel,
                openSettings = flow::openSettings,
                quit = window::requestClose,
            ),
        )
    }

    private fun resetPlayer() {
        val spawn = scene.settings.spawn
        camera.rotation.zero()
        playerController.resetSceneState()
        playerController.teleport(Vector3f(spawn[0], spawn[1], spawn[2]))
        audio.stopEffects()
    }
}
