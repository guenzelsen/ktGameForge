import org.joml.Matrix4f
import org.joml.Vector3f
import kotlin.math.cos
import kotlin.math.sin

class Camera {
    val position = Vector3f(0f, 0f, 3f) // Start back 3 units
    val rotation = Vector3f(0f, 0f, 0f) // Pitch, Yaw, Roll
    val sensitivity = 0.1f // Sensitivity: How fast the camera turns

    fun rotate(xOffset: Float, yOffset: Float) {
        rotation.y += xOffset * sensitivity // Yaw (Left/Right)
        rotation.x += yOffset * sensitivity // Pitch (Up/Down)

        // Constraint: Don't let the player break their neck (look too far up/down)
        if (rotation.x > 89.0f) rotation.x = 89.0f
        if (rotation.x < -89.0f) rotation.x = -89.0f
    }

    fun move (offsetX: Float, offsetY: Float, offsetZ: Float) {
        // In a real engine, we'd use math to move "forward" relative to rotation.
        // For now, let's just move along global axes for simplicity.
        if (offsetZ != 0f) {
            position.x += (sin(Math.toRadians(rotation.y.toDouble())) * -1.0f * offsetZ).toFloat()
            position.z += (cos(Math.toRadians(rotation.y.toDouble())) * offsetZ).toFloat()
        }
        if (offsetX != 0f) {
            position.x += (sin(Math.toRadians((rotation.y - 90).toDouble())) * -1.0f * offsetX).toFloat()
            position.z += (cos(Math.toRadians((rotation.y - 90).toDouble())) * offsetX).toFloat()
        }
        position.y += offsetY
    }

    fun getViewMatrix(): Matrix4f {
        val viewMatrix = Matrix4f()
        viewMatrix.identity()
        // 1. Rotate the world opposite to camera rotation
        viewMatrix.rotate(Math.toRadians(rotation.x.toDouble()).toFloat(), 1f, 0f, 0f)
        viewMatrix.rotate(Math.toRadians(rotation.y.toDouble()).toFloat(), 0f, 1f, 0f)
        // 2. Move the world opposite to camera position
        viewMatrix.translate(-position.x, -position.y, -position.z)
        return viewMatrix
    }
}