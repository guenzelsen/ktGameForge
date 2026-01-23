package com.kotlin.game.engine.core

import org.lwjgl.glfw.GLFW.glfwGetTime

object Time {
    var deltaTime: Float = 0.0f
        private set
    private var lastTime: Double = 0.0

    fun init() {
        lastTime = glfwGetTime()
    }

    fun update() {
        val currentTime = glfwGetTime()
        deltaTime = (currentTime - lastTime).toFloat()
        lastTime = currentTime
    }
}