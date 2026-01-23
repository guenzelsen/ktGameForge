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
}