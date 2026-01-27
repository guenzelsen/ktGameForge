package com.kotlin.game.engine.core

import com.kotlin.game.engine.data.Data
import com.kotlin.game.engine.graphics.*
import com.kotlin.game.engine.input.CameraController
import com.kotlin.game.engine.input.Input
import com.kotlin.game.engine.physics.PhysicsSystem
import com.kotlin.game.engine.physics.Ray
import com.kotlin.game.engine.scene.GameObject
import com.kotlin.game.engine.scene.Scene
import com.kotlin.game.engine.scene.createGameObjectFromModel
import org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_1

fun main() {
    val window = Window("Kotlin Engine", 800, 600)
    val input = Input(window.handle)
    val camera = Camera(800, 600)
    val renderer = MasterRenderer(window)
    val scene = Scene()
    val controller = CameraController(camera, input, scene)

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

    // Game Loop

    Time.init()
    while (!window.shouldClose()) {
        Time.update()
        window.updateTitleWithFPS()

        // --- 1. INPUT ---
        controller.update()

        // --- RAYCASTING LOGIC ---
        // Check for click (Button 0 is Left Click)
        if (input.isMouseButtonPressed(GLFW_MOUSE_BUTTON_1)) {

            // 1. Create Ray from Camera
            // Origin: Camera Position
            // Direction: Camera Forward Vector (Using the helper we added earlier)
            val ray = Ray(camera.position, camera.getForward())

            // 2. Fire!
            val hitObject = PhysicsSystem.raycast(ray, scene)

            if (hitObject != null) {
                println("HIT! Deleting object.")

                // Remove from scene
                scene.gameObjects.remove(hitObject)
                hitObject.cleanup()

                // Optional: Simple "debounce" so we don't delete 60 objects per second
                // A real Input system would have "isMouseButtonJustPressed"
                Thread.sleep(200)
            } else {
                println("Missed.")
            }
        }

        scene.update(Time.deltaTime)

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
