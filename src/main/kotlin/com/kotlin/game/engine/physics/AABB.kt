package com.kotlin.game.engine.physics

import org.joml.Vector3f

/** An axis-aligned box used for overlap and ray tests. */
class AABB(val min: Vector3f, val max: Vector3f) {
    /** Checks whether two axis-aligned boxes overlap. */
    fun intersects(other: AABB): Boolean =
        min.x <= other.max.x && max.x >= other.min.x &&
            min.y <= other.max.y && max.y >= other.min.y &&
            min.z <= other.max.z && max.z >= other.min.z

    /** Returns the distance to the first ray hit, if any. */
    fun intersectRay(ray: Ray): Float? {
        var near = Float.NEGATIVE_INFINITY
        var far = Float.POSITIVE_INFINITY
        for (axis in 0..2) {
            val origin = ray.origin[axis]
            val direction = ray.direction[axis]
            if (direction == 0f) {
                if (origin < min[axis] || origin > max[axis]) return null
                continue
            }
            val first = (min[axis] - origin) / direction
            val second = (max[axis] - origin) / direction
            near = maxOf(near, minOf(first, second))
            far = minOf(far, maxOf(first, second))
            if (near > far) return null
        }
        if (far < 0f || near == Float.NEGATIVE_INFINITY) return null
        return maxOf(near, 0f)
    }
}
