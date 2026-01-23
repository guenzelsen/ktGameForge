package com.kotlin.game.engine.input

import com.kotlin.game.engine.core.Time
import com.kotlin.game.engine.graphics.Camera
import org.lwjgl.glfw.GLFW.GLFW_KEY_A
import org.lwjgl.glfw.GLFW.GLFW_KEY_D
import org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT
import org.lwjgl.glfw.GLFW.GLFW_KEY_S
import org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE
import org.lwjgl.glfw.GLFW.GLFW_KEY_W

class CameraController(private val camera: Camera, private val speed: Float = 2.5f) {
    fun update(windowHandle: Long) {
        val velocity = speed * Time.deltaTime

        if (Input.isKeyPressed(GLFW_KEY_W)) camera.move(0f, 0f, -velocity)
        if (Input.isKeyPressed(GLFW_KEY_S)) camera.move(0f, 0f, velocity)
        if (Input.isKeyPressed(GLFW_KEY_A)) camera.move(-velocity, 0f, 0f)
        if (Input.isKeyPressed(GLFW_KEY_D)) camera.move(velocity, 0f, 0f)
        if (Input.isKeyPressed(GLFW_KEY_SPACE)) camera.move(0f, velocity, 0f)
        if (Input.isKeyPressed(GLFW_KEY_LEFT_SHIFT)) camera.move(0f, -velocity, 0f)

        Input.updateMouse(windowHandle, camera)
    }
}