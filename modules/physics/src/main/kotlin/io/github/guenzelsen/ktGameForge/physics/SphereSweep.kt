package io.github.guenzelsen.ktGameForge.physics

import io.github.guenzelsen.ktGameForge.math.AABB
import org.joml.Vector3f

/**
 * Sweeps a sphere through a convex solid. Used for the character capsule, whose rounded ends and sides let it slide
 * past corners that a box would catch on.
 */
object SphereSweep {
    private const val MAXIMUM_ITERATIONS = 128
    private const val MINIMUM_LENGTH = 1e-9f

    /** The first contact: [time] is the fraction of the motion travelled and [normal] points away from the solid. */
    class Hit(
        val time: Float,
        val normal: Vector3f,
    )

    /**
     * Returns the first contact of a sphere of [radius] at [center] moving along [delta], or null. A sphere that starts
     * overlapping or inside the solid is ignored so that bodies can separate. A contact only blocks when the motion goes
     * toward the solid: touching while sliding along a face is allowed. Conservative advancement steps by the distance
     * gap, which bounds how far the sphere can reach in one step.
     */
    fun sweep(
        center: Vector3f,
        delta: Vector3f,
        radius: Float,
        planes: List<Plane>,
    ): Hit? {
        val length = delta.length()
        if (length <= MINIMUM_LENGTH) return null
        var time = 0f
        repeat(MAXIMUM_ITERATIONS) {
            val position = Vector3f(delta).mul(time).add(center)
            val closest = ConvexDistance.closest(position, planes)
            if (closest.distance <= 0f) return null
            val gap = closest.distance - radius
            if (gap < -AABB.CONTACT_EPSILON) return null
            if (gap <= AABB.CONTACT_EPSILON) {
                val normal = Vector3f(position).sub(closest.point).div(closest.distance)
                return if (normal.dot(delta) < 0f) Hit(time, normal) else null
            }
            time += gap / length
            if (time >= 1f) return null
        }
        return null
    }
}
