package com.kotlin.game.engine.input

import com.kotlin.game.engine.graphics.Camera
import com.kotlin.game.engine.physics.PhysicsSystem
import com.kotlin.game.engine.physics.Ray
import com.kotlin.game.engine.scene.*
import org.joml.Vector3f
import org.lwjgl.glfw.GLFW.*

/** Handles player movement and interaction during simulation. */
class PlayerController(
    private val camera: Camera, // We control the camera's position
    private val input: Input,
    private val scene: Scene,
    private val actions: InputActions = InputActions(),
) {
    private companion object {
        const val WALK_SPEED = 5f
        const val PLAYER_WIDTH = 0.5f
        const val PLAYER_HEIGHT = 1.8f
        const val HOLD_DISTANCE = 2.5f
        const val THROW_SPEED = 25f
    }
    // --- SETTINGS ---
    private val walkSpeed = WALK_SPEED
    private val colliderSize = Vector3f(PLAYER_WIDTH, PLAYER_HEIGHT, PLAYER_WIDTH)

    // --- STATE ---
    private var verticalVelocity = 0f
    private var isGrounded = false
    val interaction = ObjectInteraction(scene, actions.interactionDistance)

    /** Shows a reusable prompt for a held or reachable object. */
    fun interactionPrompt(): String? {
        interaction.held?.let { return "${actions.label(InputActionNames.INTERACT)} drop ${it.name}" }
        val ray = Ray(camera.position, camera.getForward())
        val obj = PhysicsSystem.raycast(ray, scene, actions.interactionDistance) ?: return null
        val interactable = obj.component<Interactable>() ?: return null
        if (obj.component<RigidBody>()?.config?.body != BodyTypes.DYNAMIC) return null
        if ((obj.colliderBounds()?.intersectRay(ray) ?: return null) > interactable.config.distance) return null
        return "${actions.label(InputActionNames.INTERACT)} pick up ${obj.name}"
    }

    /** Describes current gameplay bindings. */
    fun controlLabels(): String = actions.controls()

    /** Clears movement and interaction state after loading a scene. */
    fun resetSceneState() {
        interaction.release()
        verticalVelocity = 0f
        isGrounded = false
    }

    /** Updates player movement and collision response. */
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

            if (input.isKeyPressed(actions.key(InputActionNames.FORWARD))) walkVel.add(Vector3f(forward).mul(moveSpeed))
            if (input.isKeyPressed(actions.key(InputActionNames.BACK))) walkVel.sub(Vector3f(forward).mul(moveSpeed))
            if (input.isKeyPressed(actions.key(InputActionNames.RIGHT))) walkVel.add(Vector3f(right).mul(moveSpeed))
            if (input.isKeyPressed(actions.key(InputActionNames.LEFT))) walkVel.sub(Vector3f(right).mul(moveSpeed))

            if (isGrounded && input.isKeyPressed(actions.key(InputActionNames.JUMP))) {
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

    /** Handles player pickup and release input. */
    fun handleInteraction(keyboardCaptured: Boolean, mouseCaptured: Boolean) {
        if (!input.isCursorLocked) return
        interaction.moveHeld(Vector3f(camera.position).add(camera.getForward().mul(HOLD_DISTANCE)))
        if (input.isKeyJustPressed(actions.key(InputActionNames.INTERACT), keyboardCaptured)) {
            if (interaction.held == null) interaction.pickUp(Ray(camera.position, camera.getForward()))
            else interaction.release()
        }
        if (input.isMouseButtonJustPressed(actions.throwButton, mouseCaptured)) {
            interaction.release(camera.getForward().mul(THROW_SPEED))
        }
    }
}
