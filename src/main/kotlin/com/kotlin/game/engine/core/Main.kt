package com.kotlin.game.engine.core

import com.kotlin.game.engine.graphics.*
import com.kotlin.game.engine.input.CameraController
import com.kotlin.game.engine.input.Input
import com.kotlin.game.engine.physics.AABB
import com.kotlin.game.engine.scene.Scene
import com.kotlin.game.engine.scene.createGameObjectFromModel
import org.joml.Vector3f

fun main() {
    val window = Window("Kotlin Engine", 800, 600)
    val input = Input(window.handle)
    val camera = Camera(800, 600)
    val controller = CameraController(camera)
    val renderer = MasterRenderer(window)
    val scene = Scene()

    window.onResize { width, height -> camera.updateProjection(width, height) }

    val cactus = createGameObjectFromModel("src/main/resources/models/cactus_tall.obj")
    scene.add(cactus)
    // Skybox Shaders
    val skyboxPaths = listOf(
        "src/main/resources/textures/right.png", "src/main/resources/textures/left.png", "src/main/resources/textures/top.png",
        "src/main/resources/textures/bottom.png", "src/main/resources/textures/back.png", "src/main/resources/textures/front.png",
    )

    scene.skybox = Skybox(skyboxPaths)

    // Game Loop

    Time.init()
    while (!window.shouldClose()) {
        Time.update()
        window.updateTitleWithFPS()

        // --- 1. INPUT ---
        controller.update(input)

        val playerSize = 0.5f
        val playerMin = Vector3f(camera.position.x - playerSize, camera.position.y - 1.5f, camera.position.z - playerSize)
        val playerMax = Vector3f(camera.position.x + playerSize, camera.position.y + 0.5f, camera.position.z + playerSize)
        val playerBox = AABB(playerMin, playerMax)

        val cactusBox = cactus.getAABB()

        if (cactusBox != null && playerBox.intersects(cactusBox)) {
            println("BONK! Colision detected")
        }

        // --- 2. RENDER ---
        renderer.render(scene, camera)

        window.update()
    }

    // 4. Cleanup
    Texture.cleanup()
    cactus.cleanup()
    window.cleanup()
    renderer.cleanup()
    scene.cleanup()
}
