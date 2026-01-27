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

    // State Variables
    private var verticalVelocity = 0f
    private var isGrounded = false

    fun update() {
        // 1. Calculate INTENDED Velocity (Input)
        val velocity = Vector3f(0f, 0f, 0f)
        val moveSpeed = speed * Time.deltaTime

        val forward = camera.getForward()
        forward.y = 0f // Flatten forward vector so we don't fly up looking at sky
        forward.normalize()
        val right = camera.getRight()

        if (input.isKeyPressed(GLFW_KEY_W)) velocity.add(forward.mul(moveSpeed))
        if (input.isKeyPressed(GLFW_KEY_S)) velocity.sub(forward.mul(moveSpeed))
        if (input.isKeyPressed(GLFW_KEY_D)) velocity.add(right.mul(moveSpeed))
        if (input.isKeyPressed(GLFW_KEY_A)) velocity.sub(right.mul(moveSpeed))

        // 2. Ask Physics System to apply movement safely
        PhysicsSystem.moveWithSlide(camera.position, velocity, colliderSize, scene)

        verticalVelocity -= PhysicsSystem.GRAVITY * Time.deltaTime

        if (isGrounded && input.isKeyPressed(GLFW_KEY_SPACE)) {
            verticalVelocity = PhysicsSystem.JUMP_FORCE
            isGrounded = false
        }

        val yMove = verticalVelocity * Time.deltaTime
        val hitSomething = PhysicsSystem.moveVertical(camera.position, yMove, colliderSize, scene)
        if (hitSomething) {
            if (verticalVelocity < 0) {
                isGrounded = true
            }

            verticalVelocity = 0f
        } else {
            isGrounded = false
        }

        // 3. Mouse Rotation (Unchanged)
        input.updateMouse(camera)
    }
}