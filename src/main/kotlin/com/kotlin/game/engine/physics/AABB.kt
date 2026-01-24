package com.kotlin.game.engine.physics

import org.joml.Vector3f

class AABB(
    val min: Vector3f,
    val max: Vector3f,
) {
    fun intersects(other: AABB): Boolean {
        return (this.min.x <= other.max.x && this.max.x >= other.min.x) &&
                (this.min.y <= other.max.y && this.max.y >= other.min.y) &&
                (this.min.z <= other.max.z && this.max.z >= other.min.z)
    
    }

    // Returns the distance to the intersection, or null if missed
    fun intersectRay(ray: Ray): Float? {
        // 1. Calculate intersection distances for X planes
        // (We use 1.0/direction to avoid division by zero)
        val invDirX = 1.0f / ray.direction.x
        var tMin = (min.x - ray.origin.x) * invDirX
        var tMax = (max.x - ray.origin.x) * invDirX

        if (tMin > tMax) { val temp = tMin; tMin = tMax; tMax = temp } // Swap

        // 2. Calculate intersection for Y planes
        val invDirY = 1.0f / ray.direction.y
        var tyMin = (min.y - ray.origin.y) * invDirY
        var tyMax = (max.y - ray.origin.y) * invDirY

        if (tyMin > tyMax) { val temp = tyMin; tyMin = tyMax; tyMax = temp }

        // Check if we missed on Y
        if ((tMin > tyMax) || (tyMin > tMax)) return null

        // Narrow down the intersection window
        if (tyMin > tMin) tMin = tyMin
        if (tyMax < tMax) tMax = tyMax

        // 3. Calculate intersection for Z planes
        val invDirZ = 1.0f / ray.direction.z
        var tzMin = (min.z - ray.origin.z) * invDirZ
        var tzMax = (max.z - ray.origin.z) * invDirZ

        if (tzMin > tzMax) { val temp = tzMin; tzMin = tzMax; tzMax = temp }

        if ((tMin > tzMax) || (tzMin > tMax)) return null

        if (tzMin > tMin) tMin = tzMin
        if (tzMax < tMax) tMax = tzMax

        // Final check: Is the collision in front of us?
        // tMin is the distance to the "entry point".
        return if (tMax > 0) tMin else null
    }
}