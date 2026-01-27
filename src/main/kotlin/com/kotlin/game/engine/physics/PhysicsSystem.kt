package com.kotlin.game.engine.physics

import com.kotlin.game.engine.scene.GameObject
import com.kotlin.game.engine.scene.Scene
import org.joml.Vector3f

object PhysicsSystem {
    const val GRAVITY = 18.0f
    const val JUMP_FORCE = 8.0f
    const val AIR_DRAG = 0.98f
    const val FRICTION = 0.8f

    fun updateGameObject(obj: GameObject, dt: Float, scene: Scene) {
        if (!obj.useGravity) return

        obj.velocity.y -= GRAVITY * dt
        obj.velocity.x *= AIR_DRAG
        obj.velocity.z *= AIR_DRAG

        val move = Vector3f(obj.velocity).mul(dt)

        val yMove = obj.velocity.y * dt

        val bounds = obj.getAABB() ?: return

        val colliderSize = Vector3f(
            bounds.max.x - bounds.min.x,
            bounds.max.y - bounds.min.y,
            bounds.max.z - bounds.min.z
        )
        // horizontal move
        val horizontalVel = Vector3f(move.x, 0f, move.z)
        moveWithSlide(obj.transform.position, horizontalVel, colliderSize, scene, obj)
        // vertical move
        val hitSomething = moveVertical(obj.transform.position, yMove, colliderSize, scene, obj)
        if (hitSomething) {
            if (obj.velocity.y < 0) {
                obj.isGrounded = true
                obj.velocity.x *= FRICTION
                obj.velocity.z *= FRICTION
            }
            obj.velocity.y = 0f
        } else {
            obj.isGrounded = false
        }
    }

    // Helper: Returns true if 'box' hits anything in 'scene'
    fun isColliding(box: AABB, scene: Scene, ignore: GameObject?): Boolean {
        for (obj in scene.gameObjects) {
            // Skip ourselves
            if (obj === ignore) continue

            val objBox = obj.getAABB()
            if (objBox != null && box.intersects(objBox)) {
                return true
            }
        }
        return false
    }

    // The "Slide" Logic
    fun moveWithSlide(position: Vector3f, velocity: Vector3f, colliderSize: Vector3f, scene: Scene, ignore: GameObject? = null) {
        val startPos = Vector3f(position)

        position.x += velocity.x
        if (checkCollisionAt(position, colliderSize, scene, ignore)) {
            position.x = startPos.x
        }

        position.z += velocity.z
        if (checkCollisionAt(position, colliderSize, scene, ignore)) {
            position.z = startPos.z
        }
    }

    fun moveVertical(position: Vector3f, amount: Float, colliderSize: Vector3f, scene: Scene, ignore: GameObject? = null): Boolean {
        position.y += amount

        if (checkCollisionAt(position, colliderSize, scene, ignore)) {
            position.y -= amount
            return true
        }
        return false
    }

    fun raycast(ray: Ray, scene: Scene): GameObject? {
        var closestObject: GameObject? = null
        var minDistance = Float.MAX_VALUE

        scene.gameObjects.forEach { obj ->
            val box = obj.getAABB() ?: return@forEach
            val distance = box.intersectRay(ray) ?: return@forEach
            if (distance < minDistance && distance >= 0) {
                minDistance = distance
                closestObject = obj
            }
        }
        return closestObject
    }

    private fun checkCollisionAt(pos: Vector3f, size: Vector3f, scene: Scene, ignore: GameObject?): Boolean {
        // Construct a temporary box at the requested position
        // Assuming 'pos' is the center/eye level
        val min = Vector3f(pos.x - size.x/2, pos.y - size.y + 0.2f, pos.z - size.z/2)
        val max = Vector3f(pos.x + size.x/2, pos.y + 0.2f, pos.z + size.z/2)
        return isColliding(AABB(min, max), scene, ignore)
    }
}