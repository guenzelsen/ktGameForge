package io.github.guenzelsen.ktGameForge.controls

import io.github.guenzelsen.ktGameForge.input.api.GamepadButton
import io.github.guenzelsen.ktGameForge.input.api.InputState
import io.github.guenzelsen.ktGameForge.math.Camera
import io.github.guenzelsen.ktGameForge.math.Ray
import io.github.guenzelsen.ktGameForge.physics.api.CollisionQueries
import io.github.guenzelsen.ktGameForge.physics.api.PlayerBody
import io.github.guenzelsen.ktGameForge.scene.BodyTypes
import io.github.guenzelsen.ktGameForge.scene.Interactable
import io.github.guenzelsen.ktGameForge.scene.RigidBody
import io.github.guenzelsen.ktGameForge.scene.Scene
import org.joml.Vector3f
import kotlin.math.hypot

/**
 * Maps keyboard, mouse, and the camera onto the scene's [PlayerBody]. Call [update] before each
 * simulation step and [syncCamera] after it, so the camera follows the simulated eye.
 */
class PlayerController(
    private val camera: Camera,
    private val input: InputState,
    private val scene: Scene,
    private val actions: InputActions = InputActions(),
) {
    private companion object {
        const val HOLD_DISTANCE = 2.5f
        const val THROW_SPEED = 25f
        const val GAMEPAD_CONTROLS = "Gamepad: sticks move/look, A jump, X pick up/drop, RB/RT throw, Start pause"
    }

    private val player get() = scene.services.require<PlayerBody>()
    private val collisions get() = scene.services.require<CollisionQueries>()

    val interaction = ObjectInteraction(scene, actions.interactionDistance)

    private var jumpBlocked = false

    /** Ignores jump until it has been released, so the press that closed a menu does not also jump. */
    fun blockJumpUntilReleased() {
        jumpBlocked = true
    }

    private fun interactLabel(): String {
        val key = actions.label(InputActionNames.INTERACT)
        return if (input.gamepadConnected) "$key / X" else key
    }

    /** Shows a reusable prompt for a held or reachable object. */
    fun interactionPrompt(): String? {
        interaction.held?.let { return "${interactLabel()} drop ${it.name}" }
        val ray = Ray(camera.position, camera.getForward())
        val obj = collisions.raycast(ray, actions.interactionDistance) ?: return null
        val interactable = obj.component<Interactable>() ?: return null
        if (obj.component<RigidBody>()?.config?.body != BodyTypes.DYNAMIC) return null
        if ((obj.colliderBounds()?.intersectRay(ray) ?: return null) > interactable.config.distance) return null
        return "${interactLabel()} pick up ${obj.name}"
    }

    /** Describes current gameplay bindings. */
    fun controlLabels(): String {
        if (!input.gamepadConnected) return actions.controls()
        val gamepad = listOf(GAMEPAD_CONTROLS, actions.gamepadControls()).filter { it.isNotEmpty() }.joinToString()
        return "${actions.controls()}\n$gamepad"
    }

    /** Releases a held object after loading a scene. Movement state is reset by [teleport]. */
    fun resetSceneState() {
        interaction.release()
    }

    /** Places the player at [point] and points the camera at the same eye position. */
    fun teleport(point: Vector3f) {
        player.teleport(point)
        camera.position.set(player.position)
    }

    /** Copies the simulated eye position to the camera. */
    fun syncCamera() {
        camera.position.set(player.position)
    }

    /** Sets this step's walk velocity and jump request from input. */
    fun update(
        dt: Float,
        uiBusy: Boolean,
    ) {
        val canControl = input.isCursorLocked && !uiBusy
        val intent = player.intent
        intent.walk.zero()
        intent.jumpRequested = false
        if (!canControl) return
        val speed = scene.settings.player.walkSpeed
        // Flatten the camera's forward vector so walking stays on the ground plane.
        val forward = camera.getForward()
        forward.y = 0f
        forward.normalize()
        val right = camera.getRight()
        val stick = input.gamepadSticks.let { StickDeadZone.apply(it.leftX, it.leftY) }
        val ahead = axis(InputActionNames.FORWARD, InputActionNames.BACK) - stick.y
        val sideways = axis(InputActionNames.RIGHT, InputActionNames.LEFT) + stick.x
        // Keys and stick together, or two keys at once, never exceed walking speed.
        val scale = speed / hypot(ahead, sideways).coerceAtLeast(1f)
        intent.walk.add(Vector3f(forward).mul(ahead * scale)).add(Vector3f(right).mul(sideways * scale))
        val jump = input.isKeyPressed(actions.key(InputActionNames.JUMP)) || input.isGamepadPressed(GamepadButton.A)
        if (!jump) jumpBlocked = false
        intent.jumpRequested = jump && !jumpBlocked
    }

    private fun axis(
        positive: String,
        negative: String,
    ): Float {
        var value = 0f
        if (input.isKeyPressed(actions.key(positive))) value += 1f
        if (input.isKeyPressed(actions.key(negative))) value -= 1f
        return value
    }

    /** Handles player pickup and release input. */
    fun handleInteraction(
        keyboardCaptured: Boolean,
        mouseCaptured: Boolean,
    ) {
        if (!input.isCursorLocked) return
        interaction.moveHeld(Vector3f(camera.position).add(camera.getForward().mul(HOLD_DISTANCE)))
        val interact =
            input.isKeyJustPressed(actions.key(InputActionNames.INTERACT), keyboardCaptured) ||
                input.isGamepadJustPressed(GamepadButton.X)
        if (interact) {
            if (interaction.held == null) {
                interaction.pickUp(Ray(camera.position, camera.getForward()))
            } else {
                interaction.release()
            }
        }
        val throwing =
            input.isMouseButtonJustPressed(actions.throwButton, mouseCaptured) ||
                input.isGamepadJustPressed(GamepadButton.RIGHT_BUMPER) ||
                input.isGamepadJustPressed(GamepadButton.RIGHT_TRIGGER)
        if (throwing) {
            interaction.release(camera.getForward().mul(THROW_SPEED))
        }
    }
}
