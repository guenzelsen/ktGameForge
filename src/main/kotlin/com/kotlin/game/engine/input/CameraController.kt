package com.kotlin.game.engine.input

import com.kotlin.game.engine.graphics.Camera

class CameraController(
    private val camera: Camera,
    private val input: Input,
) {
    fun update() {
        input.updateMouse(camera)
    }
}