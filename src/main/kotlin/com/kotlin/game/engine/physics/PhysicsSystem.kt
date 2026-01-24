package com.kotlin.game.engine.physics

import com.kotlin.game.engine.scene.GameObject
import com.kotlin.game.engine.scene.Scene
import org.joml.Vector3f

object PhysicsSystem {
    // Helper: Returns true if 'box' hits anything in 'scene'
    fun isColliding(box: AABB, scene: Scene): Boolean {
        for (obj in scene.gameObjects) {
            val objBox = obj.getAABB()
            if (objBox != null && box.intersects(objBox)) {
                return true
            }
        }
        return false
    }

    // The "Slide" Logic
    fun moveWithSlide(position: Vector3f, velocity: Vector3f, colliderSize: Vector3f, scene: Scene) {
        val startPos = Vector3f(position)

        // 1. Try X Movement
        position.x += velocity.x
        if (checkCollisionAt(position, colliderSize, scene)) {
            position.x = startPos.x
        }

        // 2. Try Z Movement
        position.z += velocity.z
        if (checkCollisionAt(position, colliderSize, scene)) {
            position.z = startPos.z
        }

        // 3. Try Y Movement (Optional, for jumping/gravity)
        position.y += velocity.y
        if (checkCollisionAt(position, colliderSize, scene)) {
            position.y = startPos.y
        }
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

    private fun checkCollisionAt(pos: Vector3f, size: Vector3f, scene: Scene): Boolean {
        // Construct a temporary box at the requested position
        // Assuming 'pos' is the center/eye level
        val min = Vector3f(pos.x - size.x/2, pos.y - size.y + 0.2f, pos.z - size.z/2)
        val max = Vector3f(pos.x + size.x/2, pos.y + 0.2f, pos.z + size.z/2)
        return isColliding(AABB(min, max), scene)
    }
}