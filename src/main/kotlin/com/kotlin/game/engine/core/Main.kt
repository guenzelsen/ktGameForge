package com.kotlin.game.engine.core

import com.kotlin.game.engine.data.Data
import com.kotlin.game.engine.graphics.Camera
import com.kotlin.game.engine.graphics.MasterRenderer
import com.kotlin.game.engine.graphics.Skybox
import com.kotlin.game.engine.graphics.Texture
import com.kotlin.game.engine.gui.EditorUi
import com.kotlin.game.engine.gui.GuiSystem
import com.kotlin.game.engine.input.CameraController
import com.kotlin.game.engine.input.Input
import com.kotlin.game.engine.input.PlayerController
import com.kotlin.game.engine.scene.GameObject
import com.kotlin.game.engine.scene.Scene
import com.kotlin.game.engine.scene.createGameObjectFromModel

const val WINDOW_WIDTH = 1920
const val WINDOW_HEIGHT = 1080

fun main(args: Array<String>) {
    val window = Window("Kotlin Engine", WINDOW_WIDTH, WINDOW_HEIGHT)
    val gui = GuiSystem(window.handle)
    val input = Input(window.handle)
    val camera = Camera(WINDOW_WIDTH, WINDOW_HEIGHT)
    val renderer = MasterRenderer(window)
    val scene = Scene()
    val cameraController = CameraController(camera, input)
    val playerController = PlayerController(camera, input, scene)

    val floorMesh = Data.generateFloorMesh(20f)
    val floor = GameObject(floorMesh)
    floor.transform.position.y = -2.0f
    scene.add(floor)

    window.onResize { width, height -> camera.updateProjection(width, height) }

    val cactus = createGameObjectFromModel("src/main/resources/models/cactus_tall.obj", "Cactus")
    cactus.useGravity = true
    scene.add(cactus)
    // Skybox Shaders
    val skyboxPaths = listOf(
        "src/main/resources/textures/right.png", "src/main/resources/textures/left.png", "src/main/resources/textures/top.png",
        "src/main/resources/textures/bottom.png", "src/main/resources/textures/back.png", "src/main/resources/textures/front.png",
    )

    scene.skybox = Skybox(skyboxPaths)

    val editorUI = EditorUi(scene)

    // Game Loop

    Time.init()
    val fixedStepClock = FixedStepClock()
    val smokeTest = "--smoke-test" in args
    var renderedFrames = 0
    try {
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
        renderer.cleanup()
        Texture.cleanup()
        window.cleanup()
    }
    if (smokeTest) {
        check(renderedFrames >= 60) { "Smoke test ended after only $renderedFrames frames" }
        println("Smoke test completed: rendered $renderedFrames frames and shut down cleanly")
    }
}
