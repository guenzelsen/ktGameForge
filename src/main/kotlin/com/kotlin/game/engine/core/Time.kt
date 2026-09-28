package com.kotlin.game.engine.core

import org.lwjgl.glfw.GLFW.glfwGetTime

/** Tracks frame timing for the main loop. */
object Time {
    var deltaTime: Float = 0.0f
        private set
    private var lastTime: Double = 0.0

    /** Initializes the frame timer. */
    fun init() {
        lastTime = glfwGetTime()
    }

    /** Measures elapsed time since the previous frame. */
    fun update() {
        val currentTime = glfwGetTime()
        deltaTime = (currentTime - lastTime).toFloat()
        lastTime = currentTime
    }
}