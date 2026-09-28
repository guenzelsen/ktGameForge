package com.kotlin.game.engine.input

import com.kotlin.game.engine.graphics.Camera
import com.kotlin.game.engine.physics.PhysicsSystem
import com.kotlin.game.engine.physics.Ray
import com.kotlin.game.engine.scene.*
import org.joml.Vector3f
import org.lwjgl.glfw.GLFW.*

class PlayerController(
    private val camera: Camera, // We control the camera's position
    private val input: Input,
    private val scene: Scene,
    private val actions: InputActions = InputActions(),
) {
    // --- SETTINGS ---
    private val walkSpeed = 5.0f
    private val colliderSize = Vector3f(0.5f, 1.8f, 0.5f)

    // --- STATE ---
    private var verticalVelocity = 0f
    private var isGrounded = false
    val interaction = ObjectInteraction(scene, actions.interactionDistance)

    fun resetSceneState() {
        interaction.release()
        verticalVelocity = 0f
        isGrounded = false
    }

    fun update(dt: Float, uiBusy: Boolean) {
        val canControl = input.isCursorLocked && !uiBusy
        handleMovement(dt, canControl)
        scene.playerPosition.set(camera.position)
    }

    private fun handleMovement(dt: Float, canControl: Boolean) {
        // 1. Calculate Walk Direction (based on where camera is looking)
        val walkVel = Vector3f(0f, 0f, 0f)
        if (canControl) {
            val moveSpeed = walkSpeed * dt
            // We get the camera's forward vector but flatten it (y=0) so we don't fly
            val forward = camera.getForward()
            forward.y = 0f
            forward.normalize()
            val right = camera.getRight()

            if (input.isKeyPressed(actions.key("forward"))) walkVel.add(Vector3f(forward).mul(moveSpeed))
            if (input.isKeyPressed(actions.key("back"))) walkVel.sub(Vector3f(forward).mul(moveSpeed))
            if (input.isKeyPressed(actions.key("right"))) walkVel.add(Vector3f(right).mul(moveSpeed))
            if (input.isKeyPressed(actions.key("left"))) walkVel.sub(Vector3f(right).mul(moveSpeed))

            if (isGrounded && input.isKeyPressed(actions.key("jump"))) {
                verticalVelocity = PhysicsSystem.JUMP_FORCE
                isGrounded = false
            }
        }


        // 2. Apply Walk (Slide)
        PhysicsSystem.moveWithSlide(camera.position, walkVel, colliderSize, scene)

        // 3. Apply Gravity
        verticalVelocity -= PhysicsSystem.GRAVITY * dt

        val yMove = verticalVelocity * dt
        val hitSomething = PhysicsSystem.moveVertical(camera.position, yMove, colliderSize, scene)

        if (hitSomething) {
            if (verticalVelocity < 0) isGrounded = true
            verticalVelocity = 0f
        } else {
            isGrounded = false
        }
    }

    fun handleInteraction(keyboardCaptured: Boolean, mouseCaptured: Boolean) {
        if (!input.isCursorLocked) return
        interaction.moveHeld(Vector3f(camera.position).add(camera.getForward().mul(2.5f)))
        if (input.isKeyJustPressed(actions.key("interact"), keyboardCaptured)) {
            if (interaction.held == null) interaction.pickUp(Ray(camera.position, camera.getForward()))
            else interaction.release()
        }
        if (input.isMouseButtonJustPressed(actions.throwButton, mouseCaptured)) {
            interaction.release(camera.getForward().mul(25f))
        }
    }
}
