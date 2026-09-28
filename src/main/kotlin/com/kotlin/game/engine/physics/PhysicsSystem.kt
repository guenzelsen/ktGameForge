package com.kotlin.game.engine.physics

import com.kotlin.game.engine.scene.*
import org.joml.Vector3f
import kotlin.math.pow

/** Applies movement, collision checks, and raycasts. */
object PhysicsSystem {
    var GRAVITY = 18.0f
    const val JUMP_FORCE = 8.0f
    const val AIR_DRAG = 0.98f
    const val FRICTION = 0.8f
    private const val REFERENCE_STEP = 1f / 60f
    private const val MINIMUM_PARENT_DETERMINANT = 1e-6f
    private const val PLAYER_LAYER = 1
    private const val PLAYER_FOOT_CLEARANCE = 0.2f

    /** Applies gravity and collision response to an object. */
    fun updateGameObject(obj: GameObject, dt: Float, scene: Scene) {
        if (obj.held) return
        val body = obj.component<RigidBody>()?.config
        if (body?.body != BodyTypes.DYNAMIC && !obj.useGravity) return
        // Dynamic bodies operate in world space; convert the final position back to local space.
        val parent = obj.transform.parent?.getWorldMatrix()
        if (parent != null && kotlin.math.abs(parent.determinant()) < MINIMUM_PARENT_DETERMINANT) return
        val position = obj.transform.getWorldMatrix().getTranslation(Vector3f())
        if (obj.useGravity) obj.velocity.y -= GRAVITY * dt
        val drag = AIR_DRAG.pow(dt / REFERENCE_STEP)
        obj.velocity.x *= drag
        obj.velocity.z *= drag

        val move = Vector3f(obj.velocity).mul(dt)

        val yMove = obj.velocity.y * dt

        val bounds = obj.colliderBounds() ?: obj.getAABB() ?: return

        val colliderSize = Vector3f(
            bounds.max.x - bounds.min.x,
            bounds.max.y - bounds.min.y,
            bounds.max.z - bounds.min.z
        )
        val offset = Vector3f(bounds.min).add(bounds.max).mul(0.5f).sub(position)
        // horizontal move
        val horizontalVel = Vector3f(move.x, 0f, move.z)
        moveWithSlide(position, horizontalVel, colliderSize, scene, obj, offset)
        // vertical move
        val hitSomething = moveVertical(position, yMove, colliderSize, scene, obj, offset)
        if (hitSomething) {
            if (obj.velocity.y < 0) {
                obj.isGrounded = true
                val friction = FRICTION.pow(dt / REFERENCE_STEP)
                obj.velocity.x *= friction
                obj.velocity.z *= friction
            }
            obj.velocity.y = 0f
        } else {
            obj.isGrounded = false
        }
        obj.transform.position.set(if (parent != null) parent.invert().transformPosition(position) else position)
    }

    /** Checks whether two collider layer masks allow contact. */
    fun layersMatch(a: GameObject, b: GameObject): Boolean {
        val ac = a.component<Collider>()?.config ?: return true
        val bc = b.component<Collider>()?.config ?: return true
        return ac.layer and bc.mask != 0 && bc.layer and ac.mask != 0
    }

    /** Checks whether a box intersects scene colliders. */
    fun isColliding(box: AABB, scene: Scene, ignore: GameObject?): Boolean {
        for (obj in scene.objects()) {
            if (obj === ignore || obj.held || obj.component<Collider>() == null) continue
            if (obj.component<RigidBody>()?.config?.body == BodyTypes.TRIGGER) continue
            if (ignore != null && !layersMatch(ignore, obj)) continue
            if (ignore == null && obj.component<Collider>()!!.config.mask and PLAYER_LAYER == 0) continue

            val objBox = obj.colliderBounds()
            if (objBox != null && box.intersects(objBox)) {
                if (ignore != null) scene.recordContact(ignore, obj)
                return true
            }
        }
        return false
    }

    /** Moves a box horizontally and slides along obstacles. */
    fun moveWithSlide(position: Vector3f, velocity: Vector3f, colliderSize: Vector3f, scene: Scene, ignore: GameObject? = null, offset: Vector3f = playerColliderOffset(colliderSize)) {
        val startPos = Vector3f(position)

        position.x += velocity.x
        if (checkCollisionAt(position, colliderSize, offset, scene, ignore)) {
            position.x = startPos.x
        }

        position.z += velocity.z
        if (checkCollisionAt(position, colliderSize, offset, scene, ignore)) {
            position.z = startPos.z
        }
    }

    /** Moves a box vertically and reports a blocking contact. */
    fun moveVertical(position: Vector3f, amount: Float, colliderSize: Vector3f, scene: Scene, ignore: GameObject? = null, offset: Vector3f = playerColliderOffset(colliderSize)): Boolean {
        position.y += amount

        if (checkCollisionAt(position, colliderSize, offset, scene, ignore)) {
            position.y -= amount
            return true
        }
        return false
    }

    /** Returns the nearest scene object hit within the distance limit. */
    fun raycast(ray: Ray, scene: Scene, maxDistance: Float = Float.MAX_VALUE): GameObject? {
        var closestObject: GameObject? = null
        var minDistance = maxDistance

        scene.objects().forEach { obj ->
            if (obj.held || obj.component<RigidBody>()?.config?.body == BodyTypes.TRIGGER) return@forEach
            val box = obj.colliderBounds() ?: obj.ownBounds() ?: return@forEach
            val distance = box.intersectRay(ray) ?: return@forEach
            if (distance < minDistance && distance >= 0) {
                minDistance = distance
                closestObject = obj
            }
        }
        return closestObject
    }

    private fun playerColliderOffset(size: Vector3f) = Vector3f(0f, -size.y / 2f + PLAYER_FOOT_CLEARANCE, 0f)

    private fun checkCollisionAt(pos: Vector3f, size: Vector3f, offset: Vector3f, scene: Scene, ignore: GameObject?): Boolean {
        val center = Vector3f(pos).add(offset)
        val half = Vector3f(size).mul(0.5f)
        val min = Vector3f(center).sub(half)
        val max = Vector3f(center).add(half)
        return isColliding(AABB(min, max), scene, ignore)
    }
}
