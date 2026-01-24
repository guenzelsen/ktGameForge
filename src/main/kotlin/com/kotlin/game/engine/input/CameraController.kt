package com.kotlin.game.engine.input

import com.kotlin.game.engine.core.Time
import com.kotlin.game.engine.graphics.Camera
import com.kotlin.game.engine.physics.AABB
import com.kotlin.game.engine.scene.Scene
import org.joml.Vector3f
import org.lwjgl.glfw.GLFW.GLFW_KEY_A
import org.lwjgl.glfw.GLFW.GLFW_KEY_D
import org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT
import org.lwjgl.glfw.GLFW.GLFW_KEY_S
import org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE
import org.lwjgl.glfw.GLFW.GLFW_KEY_W

class CameraController(
    private val camera: Camera,
    private val input: Input,
    private val scene: Scene,
    private val speed: Float = 2.5f
) {

    private val playerWidth = 0.5f
    private val playerHeight = 1.8f

    fun update() {
        // Position start-frame
        val startPos = Vector3f(camera.position)

        val velocity = speed * Time.deltaTime

        if (input.isKeyPressed(GLFW_KEY_W)) camera.move(0f, 0f, -velocity)
        if (input.isKeyPressed(GLFW_KEY_S)) camera.move(0f, 0f, velocity)
        if (input.isKeyPressed(GLFW_KEY_A)) camera.move(-velocity, 0f, 0f)
        if (input.isKeyPressed(GLFW_KEY_D)) camera.move(velocity, 0f, 0f)
        if (input.isKeyPressed(GLFW_KEY_SPACE)) camera.move(0f, velocity, 0f)
        if (input.isKeyPressed(GLFW_KEY_LEFT_SHIFT)) camera.move(0f, -velocity, 0f)

        input.updateMouse(camera)

        // Position we want to be
        val targetPos = Vector3f(camera.position)

        camera.position.set(startPos)

        camera.position.x = targetPos.x
        if (checkCollision()) {
            camera.position.x = startPos.x
        }
        camera.position.z = targetPos.z
        if (checkCollision()) {
            camera.position.z = startPos.z
        }

        camera.position.y = targetPos.y
    }

    private fun checkCollision(): Boolean {
        // 1. Create the Player Box at the CURRENT camera position
        // Camera is at the eyes, so feet are (y - height)
        val min = Vector3f(
            camera.position.x - playerWidth / 2f,
            camera.position.y - playerHeight + 0.2f, // +0.2 helps step over tiny bumps
            camera.position.z - playerWidth / 2f
        )
        val max = Vector3f(
            camera.position.x + playerWidth / 2f,
            camera.position.y + 0.2f, // Top of head
            camera.position.z + playerWidth / 2f
        )
        val playerBox = AABB(min, max)

        // 2. Check against every object in the scene
        scene.gameObjects.forEach { obj ->
            val objBox = obj.getAABB()

            // Only check valid boxes that intersect ours
            if (objBox != null && playerBox.intersects(objBox)) {
                return true
            }
        }

        return false
    }
}