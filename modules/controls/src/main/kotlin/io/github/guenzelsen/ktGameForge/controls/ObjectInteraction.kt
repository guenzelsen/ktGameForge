package io.github.guenzelsen.ktGameForge.controls

import io.github.guenzelsen.ktGameForge.math.Ray
import io.github.guenzelsen.ktGameForge.physics.api.CollisionQueries
import io.github.guenzelsen.ktGameForge.scene.BodyTypes
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.Interactable
import io.github.guenzelsen.ktGameForge.scene.RigidBody
import io.github.guenzelsen.ktGameForge.scene.Scene
import org.joml.Vector3f

/** Picks up, moves, and releases physics objects. */
class ObjectInteraction(
    private val scene: Scene,
    private val distance: Float = DEFAULT_DISTANCE,
) {
    private companion object {
        const val DEFAULT_DISTANCE = 4f
        const val MINIMUM_PARENT_DETERMINANT = 1e-6f
    }

    private val collisions get() = scene.services.require<CollisionQueries>()

    var held: GameObject? = null
        private set

    /** Picks the nearest dynamic object hit by the ray. */
    fun pickUp(ray: Ray): Boolean {
        if (held != null) return false
        val obj = collisions.raycast(ray, distance) ?: return false
        val interaction = obj.component<Interactable>() ?: return false
        if (obj.component<RigidBody>()?.config?.body != BodyTypes.DYNAMIC) return false
        val hitDistance = obj.colliderBounds()?.intersectRay(ray) ?: return false
        if (hitDistance > interaction.config.distance) return false
        held = obj
        obj.held = true
        obj.velocity.zero()
        return true
    }

    /** Moves the held object toward a world-space target. */
    fun moveHeld(target: Vector3f) {
        val obj = held ?: return
        val parent = obj.transform.parent?.getWorldMatrix()
        if (parent != null && kotlin.math.abs(parent.determinant()) < MINIMUM_PARENT_DETERMINANT) return
        val previous = Vector3f(obj.transform.position)
        obj.transform.position.set(parent?.invert()?.transformPosition(Vector3f(target)) ?: target)
        // Keep the last valid hand position when the target is inside a wall or the floor.
        if (obj.colliderBounds()?.let { collisions.isColliding(it, obj) } == true) obj.transform.position.set(previous)
        obj.velocity.zero()
        obj.isGrounded = false
    }

    /** Releases the held object with the given velocity. */
    fun release(velocity: Vector3f = Vector3f()) {
        held?.let {
            it.held = false
            it.velocity.set(velocity)
            it.isGrounded = false
        }
        held = null
    }
}
