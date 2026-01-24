package com.kotlin.game.engine.input

import com.kotlin.game.engine.core.Time
import com.kotlin.game.engine.graphics.Camera
import com.kotlin.game.engine.physics.PhysicsSystem
import com.kotlin.game.engine.scene.Scene
import org.joml.Vector3f
import org.lwjgl.glfw.GLFW.*

class CameraController(
    private val camera: Camera,
    private val input: Input,
    private val scene: Scene,
    private val speed: Float = 2.5f
) {
    private val colliderSize = Vector3f(0.5f, 1.8f, 0.5f)

    fun update() {
        // 1. Calculate INTENDED Velocity (Input)
        // Note: We are NOT moving camera.position here anymore!
        // We are just calculating "How much do I WANT to move?"
        val velocity = Vector3f(0f, 0f, 0f)
        val moveSpeed = speed * Time.deltaTime

        val forward = camera.getForward() // Returns vector pointing where you look
        val right = camera.getRight()     // Returns vector pointing to your right

        if (input.isKeyPressed(GLFW_KEY_W)) velocity.add(forward.mul(moveSpeed))
        if (input.isKeyPressed(GLFW_KEY_S)) velocity.sub(forward.mul(moveSpeed))
        if (input.isKeyPressed(GLFW_KEY_D)) velocity.add(right.mul(moveSpeed))
        if (input.isKeyPressed(GLFW_KEY_A)) velocity.sub(right.mul(moveSpeed))

        // 2. Ask Physics System to apply movement safely
        PhysicsSystem.moveWithSlide(camera.position, velocity, colliderSize, scene)

        // 3. Mouse Rotation (Unchanged)
        input.updateMouse(camera)
    }
}