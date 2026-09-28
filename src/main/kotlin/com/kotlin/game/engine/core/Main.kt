package com.kotlin.game.engine.core

import com.kotlin.game.engine.graphics.Camera
import com.kotlin.game.engine.graphics.MasterRenderer
import com.kotlin.game.engine.graphics.Texture
import com.kotlin.game.engine.gui.EditorUi
import com.kotlin.game.engine.gui.GuiSystem
import com.kotlin.game.engine.input.CameraController
import com.kotlin.game.engine.input.Input
import com.kotlin.game.engine.input.PlayerController
import com.kotlin.game.engine.scene.AssetManager
import com.kotlin.game.engine.scene.Scene
import com.kotlin.game.engine.scene.SceneFiles
import com.kotlin.game.engine.scene.ScenePersistence
import java.nio.file.Path

const val WINDOW_WIDTH = 1920
const val WINDOW_HEIGHT = 1080

fun main(args: Array<String>) {
    if ("--physics-benchmark" in args) { PhysicsBenchmark.run(); return }
    val settings = LaunchSettings(args)
    val audio = com.kotlin.game.engine.audio.AudioPlayer()
    val window = Window("Kotlin Engine", WINDOW_WIDTH, WINDOW_HEIGHT)
    val gui = GuiSystem(window.handle, !settings.gameMode)
    val input = Input(window.handle)
    val camera = Camera(WINDOW_WIDTH, WINDOW_HEIGHT)
    val renderer = MasterRenderer(window)
    val scene = Scene()
    val assets = AssetManager()
    val cameraController = CameraController(camera, input)
    val playerController = PlayerController(camera, input, scene, com.kotlin.game.engine.input.InputActions(settings.inputPath))
    scene.playSound = audio::play

    val smokeTest = "--smoke-test" in args || "--editor-smoke-test" in args || "--gameplay-smoke-test" in args
    if (smokeTest) imgui.ImGui.getIO().setIniFilename(null)
    var renderedFrames = 0
    var viewport: com.kotlin.game.engine.gui.EditorViewport? = null
    input.setCursorMode(false)
    try {
        window.onResize { width, height -> camera.updateProjection(width, height) }
        val scenePath = settings.scenePath
        val sceneFile = if (scenePath != null) SceneFiles.read(scenePath) else {
            val sample = checkNotNull(MainKtResource.sample(if ("--editor-smoke-test" in args) "scenes/sample.scene.json" else settings.startupScene)) { "Missing bundled sample scene" }
            SceneFiles.decode(sample)
        }
        ScenePersistence.apply(scene, sceneFile, assets)
        fun resetPlayer() {
            val spawn = scene.settings.spawn
            camera.position.set(spawn[0], spawn[1], spawn[2]); camera.rotation.zero()
            scene.playerPosition.set(camera.position)
            playerController.resetSceneState(); audio.stop()
        }
        resetPlayer()
        val editorUI = EditorUi(scene, assets, scenePath, ::resetPlayer)
        if (!settings.gameMode) viewport = com.kotlin.game.engine.gui.EditorViewport(editorUI.session, input)
        if (settings.gameMode) { editorUI.session.play(); input.setCursorMode(true) }
        val editorSmoke = if ("--editor-smoke-test" in args) EditorSmokeTest(editorUI.session, assets, viewport!!) else null
        if ("--gameplay-smoke-test" in args) {
            GameplaySmokeTest.run(editorUI.session, assets, renderer)
            resetPlayer()
        }
        val measuredFrames = mutableListOf<Float>()
        val physicsFrames = mutableListOf<Double>()
        val renderTimes = mutableListOf<Double>()
        Time.init()
        val fixedStepClock = FixedStepClock()
        var previousMode = editorUI.session.mode
        while (!window.shouldClose()) {
            Time.update()
            window.updateTitleWithFPS()

            val frameStart = System.nanoTime()
            editorSmoke?.advance(renderedFrames)
            gui.update(Time.deltaTime) { editorSmoke?.queueInput(renderedFrames) }
            if (!settings.gameMode) {
                editorUI.render()
                viewport!!.render(renderer, camera, Time.deltaTime, ::resetPlayer)
            }
            if (input.isKeyJustPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE)) input.setCursorMode(false)
            if (settings.gameMode && input.isMouseButtonJustPressed(0, gui.capturesMouse())) input.setCursorMode(true)
            if (editorUI.session.mode != previousMode) {
                if (editorUI.session.mode != com.kotlin.game.engine.gui.EditorSession.Mode.PLAY) audio.stop()
                fixedStepClock.reset()
                previousMode = editorUI.session.mode
            }
            if (editorUI.session.mode == com.kotlin.game.engine.gui.EditorSession.Mode.PLAY) {
                cameraController.update(!input.isCursorLocked)
                playerController.handleInteraction(!input.isCursorLocked, !input.isCursorLocked)
                fixedStepClock.advance(Time.deltaTime.toDouble()) { step ->
                    playerController.update(step, !input.isCursorLocked)
                    scene.update(step)
                }
            } else if (editorUI.session.consumeStep()) {
                playerController.update(1f / 60f, true)
                scene.update(1f / 60f)
            }
            org.lwjgl.opengl.GL11.glViewport(0, 0, ImGuiSize.width(), ImGuiSize.height())
            org.lwjgl.opengl.GL11.glClear(org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT or org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT)

            if (settings.gameMode) {
                camera.updateProjection(ImGuiSize.width(), ImGuiSize.height())
                com.kotlin.game.engine.graphics.RenderStats.reset()
                renderer.render(scene, camera)
            }
            if (editorUI.session.mode != com.kotlin.game.engine.gui.EditorSession.Mode.EDIT) {
                com.kotlin.game.engine.gui.GameplayHud.render(scene, settings.gameMode, {
                    editorUI.session.stop(); editorUI.session.play(); resetPlayer()
                }, window::requestClose)
                audio.error?.let { imgui.ImGui.begin("Audio"); imgui.ImGui.textWrapped(it); imgui.ImGui.end() }
            }
            gui.render()
            if (smokeTest) {
                check(org.lwjgl.opengl.GL11.glGetError() == org.lwjgl.opengl.GL11.GL_NO_ERROR) { "OpenGL error during smoke test" }
                if (renderedFrames == 59) args.firstOrNull { it.startsWith("--screenshot=") }?.let {
                    EditorSmokeTest.screenshot(Path.of(it.substringAfter('=')), ImGuiSize.width(), ImGuiSize.height())
                }
            }

            if (smokeTest && renderedFrames >= 10) {
                measuredFrames.add(Time.deltaTime * 1000f)
                physicsFrames.add(scene.physicsMilliseconds)
                renderTimes.add((System.nanoTime() - frameStart) / 1_000_000.0)
            }
            input.update()
            window.update()
            renderedFrames++
            if (smokeTest && renderedFrames >= 60) window.requestClose()
        }
        if (smokeTest) {
            println("Measured 50 frames after 10 warmups: frame mean %.3f ms, p95 %.3f ms, CPU frame %.3f ms, physics %.3f ms".format(
                measuredFrames.average(), measuredFrames.sorted().getOrElse(47) { 0f }, renderTimes.average(), physicsFrames.average()))
            println("Scene draws=${com.kotlin.game.engine.graphics.RenderStats.drawCalls}, triangles=${com.kotlin.game.engine.graphics.RenderStats.triangles}, culled=${renderer.culledObjects}, overlap candidates=${scene.collisionPairChecks}")
            println("GPU: ${org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_RENDERER)}; GL: ${org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_VERSION)}")
        }

    } finally {
        audio.close()
        viewport?.close()
        input.cleanup()
        gui.cleanup()
        scene.cleanup()
        assets.close()
        renderer.cleanup()
        Texture.cleanup()
        window.cleanup()
    }
    if (smokeTest) {
        check(renderedFrames >= 60) { "Smoke test ended after only $renderedFrames frames" }
        println("Smoke test completed: rendered $renderedFrames frames and shut down cleanly")
    }
}

private object MainKtResource {
    fun sample(path: String): String? = javaClass.getResourceAsStream("/$path")?.bufferedReader()?.use { it.readText() }
}

private object ImGuiSize {
    fun width() = (imgui.ImGui.getIO().displaySizeX * imgui.ImGui.getIO().displayFramebufferScaleX).toInt()
    fun height() = (imgui.ImGui.getIO().displaySizeY * imgui.ImGui.getIO().displayFramebufferScaleY).toInt()
}
