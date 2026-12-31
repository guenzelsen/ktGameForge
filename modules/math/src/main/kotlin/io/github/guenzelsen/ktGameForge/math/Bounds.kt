package io.github.guenzelsen.ktGameForge.math

import org.joml.Matrix4f
import org.joml.Vector3f

/** Transforms axis-aligned bounds between spaces. */
object Bounds {
    /** Transforms a local AABB into world-space bounds. */
    fun transform(
        local: AABB,
        matrix: Matrix4f,
    ): AABB {
        val min = Vector3f(Float.POSITIVE_INFINITY)
        val max = Vector3f(Float.NEGATIVE_INFINITY)
        for (x in floatArrayOf(local.min.x, local.max.x)) {
            for (y in floatArrayOf(local.min.y, local.max.y)) {
                for (z in floatArrayOf(local.min.z, local.max.z)) {
                    val corner = matrix.transformPosition(Vector3f(x, y, z))
                    min.min(corner)
                    max.max(corner)
                }
            }
        }
        return AABB(min, max)
    }
}
