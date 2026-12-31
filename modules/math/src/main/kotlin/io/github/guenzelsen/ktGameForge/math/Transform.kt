package io.github.guenzelsen.ktGameForge.math

import org.joml.Matrix4f
import org.joml.Vector3f

/** Stores local position, rotation, scale, and hierarchy. */
class Transform {
    // Local data relative to parent
    val position = Vector3f(0f, 0f, 0f)
    val rotation = Vector3f(0f, 0f, 0f)
    val scale = Vector3f(1f, 1f, 1f)

    var parent: Transform? = null

    /** Builds a transform matrix without the parent transform. */
    fun getLocalMatrix(): Matrix4f {
        val matrix = Matrix4f()
        matrix.identity()
        matrix.translate(position)
        matrix.rotateX(Math.toRadians(rotation.x.toDouble()).toFloat())
        matrix.rotateY(Math.toRadians(rotation.y.toDouble()).toFloat())
        matrix.rotateZ(Math.toRadians(rotation.z.toDouble()).toFloat())
        matrix.scale(scale)
        return matrix
    }

    /** Builds a transform matrix including ancestors. */
    fun getWorldMatrix(): Matrix4f {
        val localMat = getLocalMatrix()
        return if (parent != null) {
            val parentMat = parent!!.getWorldMatrix()
            parentMat.mul(localMat)
        } else {
            localMat
        }
    }
}
