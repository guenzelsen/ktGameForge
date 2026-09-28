package com.kotlin.game.engine.input

import com.kotlin.game.engine.graphics.Camera

/** Moves the camera from input state. */
class CameraController(
    private val camera: Camera,
    private val input: Input,
) {
    /** Updates camera movement from input. */
    fun update(mouseCaptured: Boolean) {
        if (!input.isCursorLocked) return

        input.updateMouse(camera, !mouseCaptured)
    }
}
