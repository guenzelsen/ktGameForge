package io.github.guenzelsen.ktGameForge.math

import org.joml.Matrix4f
import org.joml.Vector3f
import kotlin.math.cos
import kotlin.math.sin

/** Stores view orientation and projection settings. */
class Camera(
    width: Int,
    height: Int,
) {
    private companion object {
        const val START_DISTANCE = 3f
        const val DEFAULT_SENSITIVITY = 0.1f
        const val DEFAULT_FOV_DEGREES = 60f
        const val DEFAULT_NEAR_PLANE = 0.01f
        const val DEFAULT_FAR_PLANE = 1000f
        const val MAX_PITCH_DEGREES = 89f
    }

    val position = Vector3f(0f, 0f, START_DISTANCE)
    val rotation = Vector3f()

    /** Degrees of rotation per unit of mouse movement. */
    var sensitivity = DEFAULT_SENSITIVITY

    private val projectionMatrix = Matrix4f()
    private val viewMatrix = Matrix4f()

    var fov: Float = DEFAULT_FOV_DEGREES
    var zNear: Float = DEFAULT_NEAR_PLANE
    var zFar: Float = DEFAULT_FAR_PLANE

    init {
        updateProjection(width, height)
    }

    /** Applies mouse offsets to camera orientation. */
    fun rotate(
        xOffset: Float,
        yOffset: Float,
    ) {
        turn(xOffset * sensitivity, yOffset * sensitivity)
    }

    /** Turns by [yawDegrees] to the right and [pitchDegrees] downwards, stopping short of straight up or down. */
    fun turn(
        yawDegrees: Float,
        pitchDegrees: Float,
    ) {
        rotation.y += yawDegrees
        rotation.x = (rotation.x + pitchDegrees).coerceIn(-MAX_PITCH_DEGREES, MAX_PITCH_DEGREES)
    }

    /** Returns the camera’s forward direction. */
    fun getForward(): Vector3f {
        val yaw = Math.toRadians(rotation.y.toDouble())
        val pitch = Math.toRadians(rotation.x.toDouble())
        return Vector3f(
            sin(yaw).toFloat(),
            -sin(pitch).toFloat(),
            -cos(yaw).toFloat(),
        ).normalize()
    }

    /** Returns the camera’s right direction. */
    fun getRight(): Vector3f {
        val yaw = Math.toRadians(rotation.y.toDouble())
        return Vector3f(cos(yaw).toFloat(), 0f, sin(yaw).toFloat()).normalize()
    }

    /** Rebuilds projection for the framebuffer dimensions. */
    fun updateProjection(
        width: Int,
        height: Int,
    ) {
        val aspect = if (height > 0) width.toFloat() / height.toFloat() else 1.0f

        projectionMatrix.identity()
        projectionMatrix.setPerspective(
            Math.toRadians(fov.toDouble()).toFloat(),
            aspect,
            zNear,
            zFar,
        )
    }

    /** Returns the current projection matrix. */
    fun getProjectionMatrix(): Matrix4f = projectionMatrix

    /** Returns the current view matrix. */
    fun getViewMatrix(): Matrix4f {
        viewMatrix.identity()
        viewMatrix.rotate(Math.toRadians(rotation.x.toDouble()).toFloat(), 1f, 0f, 0f)
        viewMatrix.rotate(Math.toRadians(rotation.y.toDouble()).toFloat(), 0f, 1f, 0f)
        viewMatrix.translate(-position.x, -position.y, -position.z)
        return viewMatrix
    }
}
