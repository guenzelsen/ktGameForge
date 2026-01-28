package com.kotlin.game.engine.input

import com.kotlin.game.engine.core.Time
import com.kotlin.game.engine.graphics.Camera
import com.kotlin.game.engine.physics.PhysicsSystem
import com.kotlin.game.engine.physics.Ray
import com.kotlin.game.engine.scene.GameObject
import com.kotlin.game.engine.scene.Scene
import org.joml.Vector3f
import org.lwjgl.glfw.GLFW.*

class PlayerController(
    private val camera: Camera, // We control the camera's position
    private val input: Input,
    private val scene: Scene,
) {
    // --- SETTINGS ---
    private val walkSpeed = 5.0f
    private val colliderSize = Vector3f(0.5f, 1.8f, 0.5f)

    // --- STATE ---
    private var verticalVelocity = 0f
    private var isGrounded = false
    private var heldObject: GameObject? = null

    fun update(uiBusy: Boolean) {
        val canControl = input.isCursorLocked && !uiBusy
        handleMovement(canControl)
        handleInteraction(canControl)
    }

    private fun handleMovement(canControl: Boolean) {
        // 1. Calculate Walk Direction (based on where camera is looking)
        val walkVel = Vector3f(0f, 0f, 0f)
        if (canControl) {
            val moveSpeed = walkSpeed * Time.deltaTime
            // We get the camera's forward vector but flatten it (y=0) so we don't fly
            val forward = camera.getForward()
            forward.y = 0f
            forward.normalize()
            val right = camera.getRight()

            if (input.isKeyPressed(GLFW_KEY_W)) walkVel.add(forward.mul(moveSpeed))
            if (input.isKeyPressed(GLFW_KEY_S)) walkVel.sub(forward.mul(moveSpeed))
            if (input.isKeyPressed(GLFW_KEY_D)) walkVel.add(right.mul(moveSpeed))
            if (input.isKeyPressed(GLFW_KEY_A)) walkVel.sub(right.mul(moveSpeed))

            if (isGrounded && input.isKeyPressed(GLFW_KEY_SPACE)) {
                verticalVelocity = PhysicsSystem.JUMP_FORCE
                isGrounded = false
            }
        }


        // 2. Apply Walk (Slide)
        PhysicsSystem.moveWithSlide(camera.position, walkVel, colliderSize, scene)

        // 3. Apply Gravity
        verticalVelocity -= PhysicsSystem.GRAVITY * Time.deltaTime

        val yMove = verticalVelocity * Time.deltaTime
        val hitSomething = PhysicsSystem.moveVertical(camera.position, yMove, colliderSize, scene)

        if (hitSomething) {
            if (verticalVelocity < 0) isGrounded = true
            verticalVelocity = 0f
        } else {
            isGrounded = false
        }
    }

    private fun handleInteraction(canControl: Boolean) {
        if (!canControl) return

        // 1. UPDATE HELD OBJECT POSITION
        // We do this FIRST so it snaps to hand before we decide to drop it
        heldObject?.let { obj ->
            val targetPos = Vector3f(camera.position)
            // Hold it slightly further away (3.5f) so it doesn't clip into our own player collider
            targetPos.add(camera.getForward().mul(3.5f))

            obj.transform.position.set(targetPos)
            obj.velocity.set(0f, 0f, 0f)
            obj.isGrounded = false // IMPORTANT: It is in the air!
        }

        // 2. PICK UP (E)
        if (input.isKeyJustPressed(GLFW_KEY_E,)) {
            if (heldObject == null) {
                // Try to grab
                val ray = Ray(camera.position, camera.getForward())
                val hit = PhysicsSystem.raycast(ray, scene)
                // Only pick up items that have gravity (ignore walls/floor)
                if (hit != null && hit.useGravity) {
                    heldObject = hit
                    heldObject!!.useGravity = false
                }
            } else {
                // Drop (Gently)
                heldObject!!.useGravity = true
                heldObject = null
            }
        }

        // 3. THROW (Left Click)
        // Only if we are holding something
        if (input.isMouseButtonJustPressed(GLFW_MOUSE_BUTTON_1) && heldObject != null) {
            val obj = heldObject!! // Force unwrap

            // A. Re-enable Physics
            obj.useGravity = true
            obj.isGrounded = false // Reset this so friction doesn't apply immediately

            // B. Apply Force
            val throwDir = camera.getForward()
            // Multiply by a big number (Try 20f or 30f)
            obj.velocity.set(throwDir.mul(25.0f))

            // C. Release
            heldObject = null
        }
    }
}