package com.kotlin.game.engine.core

import com.kotlin.game.engine.data.Data
import com.kotlin.game.engine.graphics.Camera
import com.kotlin.game.engine.graphics.MasterRenderer
import com.kotlin.game.engine.graphics.Skybox
import com.kotlin.game.engine.graphics.Texture
import com.kotlin.game.engine.gui.GuiSystem
import com.kotlin.game.engine.input.CameraController
import com.kotlin.game.engine.input.Input
import com.kotlin.game.engine.input.PlayerController
import com.kotlin.game.engine.physics.PhysicsSystem
import com.kotlin.game.engine.scene.GameObject
import com.kotlin.game.engine.scene.Scene
import com.kotlin.game.engine.scene.createGameObjectFromModel
import imgui.ImGui
import kotlin.math.roundToInt

fun main() {
    val window = Window("Kotlin Engine", 800, 600)
    val gui = GuiSystem(window.handle)
    val input = Input(window.handle)
    val camera = Camera(800, 600)
    val renderer = MasterRenderer(window)
    val scene = Scene()
    val cameraController = CameraController(camera, input)
    val playerController = PlayerController(camera, input, scene)

    val floorMesh = Data.generateFloorMesh(20f)
    val floor = GameObject(floorMesh)
    floor.transform.position.y = -2.0f
    scene.add(floor)

    window.onResize { width, height -> camera.updateProjection(width, height) }

    val cactus = createGameObjectFromModel("src/main/resources/models/cactus_tall.obj")
    cactus.useGravity = true
    scene.add(cactus)
    // Skybox Shaders
    val skyboxPaths = listOf(
        "src/main/resources/textures/right.png", "src/main/resources/textures/left.png", "src/main/resources/textures/top.png",
        "src/main/resources/textures/bottom.png", "src/main/resources/textures/back.png", "src/main/resources/textures/front.png",
    )

    scene.skybox = Skybox(skyboxPaths)

    val gravityParams = floatArrayOf(PhysicsSystem.GRAVITY)

    // Game Loop

    Time.init()
    while (!window.shouldClose()) {
        Time.update()
        window.updateTitleWithFPS()

        // --- 1. INPUT ---
        cameraController.update()

        playerController.update(gui.capturesKeyboard())

        scene.update(Time.deltaTime)

        // --- 2. RENDER ---
        // --- Render Scene ---
        renderer.render(scene, camera)

        // --- 3. GUI ---
        gui.update(Time.deltaTime)
        ImGui.begin("Engine Config")
        if (ImGui.sliderFloat("Gravity", gravityParams, 0.0f, 50.0f)) {
            PhysicsSystem.GRAVITY = gravityParams[0]
        }

        ImGui.text("FPS: ${(1.0f / Time.deltaTime).roundToInt()}")

        ImGui.end()

        gui.render()

        input.update()
        window.update()
    }

    // 4. Cleanup
    Texture.cleanup()
    cactus.cleanup()
    window.cleanup()
    renderer.cleanup()
    scene.cleanup()
    gui.cleanup()
}
