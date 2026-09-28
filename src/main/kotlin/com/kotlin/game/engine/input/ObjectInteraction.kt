package com.kotlin.game.engine.input

import com.kotlin.game.engine.physics.PhysicsSystem
import com.kotlin.game.engine.physics.Ray
import com.kotlin.game.engine.scene.*
import org.joml.Vector3f

class ObjectInteraction(private val scene: Scene, private val distance: Float = 4f) {
    var held: GameObject? = null
        private set
    fun pickUp(ray: Ray): Boolean {
        if (held != null) return false
        val obj = PhysicsSystem.raycast(ray, scene, distance) ?: return false
        val interaction = obj.component<Interactable>() ?: return false
        if (obj.component<RigidBody>()?.config?.body != "dynamic") return false
        val hitDistance = obj.colliderBounds()?.intersectRay(ray) ?: return false
        if (hitDistance > interaction.config.distance) return false
        held = obj; obj.held = true; obj.velocity.zero()
        return true
    }
    fun moveHeld(target: Vector3f) {
        val obj = held ?: return
        val parent = obj.transform.parent?.getWorldMatrix()
        if (parent != null && kotlin.math.abs(parent.determinant()) < 1e-6f) return
        val previous = Vector3f(obj.transform.position)
        obj.transform.position.set(parent?.invert()?.transformPosition(Vector3f(target)) ?: target)
        // Keep the last valid hand position when the target is inside a wall or the floor.
        if (obj.colliderBounds()?.let { PhysicsSystem.isColliding(it, scene, obj) } == true) obj.transform.position.set(previous)
        obj.velocity.zero(); obj.isGrounded = false
    }
    fun release(velocity: Vector3f = Vector3f()) {
        held?.let { it.held = false; it.velocity.set(velocity); it.isGrounded = false }
        held = null
    }
}
