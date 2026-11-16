package com.kotlin.game.engine.input

import com.kotlin.game.engine.graphics.Camera
import com.kotlin.game.engine.physics.PhysicsSystem
import com.kotlin.game.engine.physics.Ray
import com.kotlin.game.engine.scene.*
import org.joml.Vector3f
import org.lwjgl.glfw.GLFW.*

/**
 * Maps keyboard, mouse, and the camera onto the scene's [CharacterController]. Call [update] before each
 * [Scene.update] step and [syncCamera] after it, so the camera follows the simulated eye.
 */
class PlayerController(
    private val camera: Camera,
    private val input: Input,
    private val scene: Scene,
    private val actions: InputActions = InputActions(),
) {
    private companion object {
        const val HOLD_DISTANCE = 2.5f
        const val THROW_SPEED = 25f
    }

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

    /** Releases a held object after loading a scene. Movement state is reset by [teleport]. */
    fun resetSceneState() {
        interaction.release()
    }

    /** Places the player at [point] and points the camera at the same eye position. */
    fun teleport(point: Vector3f) {
        scene.teleportPlayer(point)
        camera.position.set(scene.playerPosition)
    }

    /** Copies the simulated eye position to the camera. */
    fun syncCamera() {
        camera.position.set(scene.playerPosition)
    }

    /** Sets this step's walk velocity and jump request from input. */
    fun update(dt: Float, uiBusy: Boolean) {
        val canControl = input.isCursorLocked && !uiBusy
        val intent = scene.character.intent
        intent.walk.zero()
        intent.jumpRequested = false
        if (!canControl) return
        val speed = scene.settings.player.walkSpeed
        // Flatten the camera's forward vector so walking stays on the ground plane.
        val forward = camera.getForward()
        forward.y = 0f
        forward.normalize()
        val right = camera.getRight()
        if (input.isKeyPressed(actions.key(InputActionNames.FORWARD))) intent.walk.add(Vector3f(forward).mul(speed))
        if (input.isKeyPressed(actions.key(InputActionNames.BACK))) intent.walk.sub(Vector3f(forward).mul(speed))
        if (input.isKeyPressed(actions.key(InputActionNames.RIGHT))) intent.walk.add(Vector3f(right).mul(speed))
        if (input.isKeyPressed(actions.key(InputActionNames.LEFT))) intent.walk.sub(Vector3f(right).mul(speed))
        if (input.isKeyPressed(actions.key(InputActionNames.JUMP))) intent.jumpRequested = true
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
