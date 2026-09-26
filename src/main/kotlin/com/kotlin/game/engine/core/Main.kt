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
    val window = Window("Kotlin Engine", WINDOW_WIDTH, WINDOW_HEIGHT)
    val gui = GuiSystem(window.handle)
    val input = Input(window.handle)
    val camera = Camera(WINDOW_WIDTH, WINDOW_HEIGHT)
    val renderer = MasterRenderer(window)
    val scene = Scene()
    val assets = AssetManager()
    val cameraController = CameraController(camera, input)
    val playerController = PlayerController(camera, input, scene)

    val smokeTest = "--smoke-test" in args
    var renderedFrames = 0
    try {
        window.onResize { width, height -> camera.updateProjection(width, height) }
        val scenePath = args.firstOrNull { it.startsWith("--scene=") }?.substringAfter('=')?.let { Path.of(it).toAbsolutePath().normalize() }
        val sceneFile = if (scenePath != null) SceneFiles.read(scenePath) else {
            val sample = checkNotNull(MainKtResource.sample()) { "Missing bundled sample scene" }
            SceneFiles.decode(sample)
        }
        ScenePersistence.apply(scene, sceneFile, assets)
        val editorUI = EditorUi(scene, assets, scenePath, playerController::resetSceneState)
        Time.init()
        val fixedStepClock = FixedStepClock()
        while (!window.shouldClose()) {
            Time.update()
            window.updateTitleWithFPS()

            // --- 1. INPUT ---
            cameraController.update(gui.capturesMouse())

            playerController.handleInteraction(gui.capturesKeyboard(), gui.capturesMouse())
            fixedStepClock.advance(Time.deltaTime.toDouble()) { step ->
                playerController.update(step, gui.capturesKeyboard())
                scene.update(step)
            }

            // --- 2. RENDER ---
            // --- Render Scene ---
            renderer.render(scene, camera)

            // --- 3. GUI ---
            gui.update(Time.deltaTime)

            editorUI.render()

            gui.render()

            input.update()
            window.update()
            renderedFrames++
            if (smokeTest && renderedFrames >= 60) window.requestClose()
        }

    } finally {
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
    fun sample(): String? = javaClass.getResourceAsStream("/scenes/sample.scene.json")?.bufferedReader()?.use { it.readText() }
}
