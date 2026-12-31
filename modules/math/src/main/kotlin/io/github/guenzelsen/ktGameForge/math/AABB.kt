package io.github.guenzelsen.ktGameForge.math

import org.joml.Vector3f

/** The first contact found while sweeping a box: [time] is the fraction of the motion travelled before contact. */
class SweepHit(
    val time: Float,
    val normal: Vector3f,
)

/** An axis-aligned box used for overlap, sweep, and ray tests. */
class AABB(
    val min: Vector3f,
    val max: Vector3f,
) {
    companion object {
        /** Overlap and penetration slack that keeps resting and sliding contacts from catching on seams. */
        const val CONTACT_EPSILON = 1e-4f
    }

    /**
     * Sweeps this box along [delta] against a stationary [other] box and returns the first contact.
     * Boxes that only touch along an axis they do not move on do not block. An obstacle this box already
     * penetrates beyond [CONTACT_EPSILON] is ignored so that overlapping bodies can separate.
     * The normal points away from [other].
     */
    fun sweep(
        delta: Vector3f,
        other: AABB,
    ): SweepHit? {
        var entry = Float.NEGATIVE_INFINITY
        var exit = Float.POSITIVE_INFINITY
        var hitAxis = -1
        for (axis in 0..2) {
            val d = delta[axis]
            if (d == 0f) {
                if (max[axis] <= other.min[axis] + CONTACT_EPSILON || min[axis] >= other.max[axis] - CONTACT_EPSILON) return null
                continue
            }
            val near: Float
            val far: Float
            if (d > 0f) {
                near = (other.min[axis] - max[axis]) / d
                far = (other.max[axis] - min[axis]) / d
            } else {
                near = (other.max[axis] - min[axis]) / d
                far = (other.min[axis] - max[axis]) / d
            }
            if (near > entry) {
                entry = near
                hitAxis = axis
            }
            exit = minOf(exit, far)
        }
        if (hitAxis < 0 || entry >= exit || entry >= 1f) return null
        if (entry * kotlin.math.abs(delta[hitAxis]) < -CONTACT_EPSILON) return null
        val normal = Vector3f()
        normal.setComponent(hitAxis, -kotlin.math.sign(delta[hitAxis]))
        return SweepHit(maxOf(entry, 0f), normal)
    }

    /** Checks whether two axis-aligned boxes overlap. */
    fun intersects(other: AABB): Boolean =
        min.x <= other.max.x &&
            max.x >= other.min.x &&
            min.y <= other.max.y &&
            max.y >= other.min.y &&
            min.z <= other.max.z &&
            max.z >= other.min.z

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
