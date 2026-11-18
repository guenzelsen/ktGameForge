package com.kotlin.game.engine.controls

import com.kotlin.game.engine.input.api.InputState
import com.kotlin.game.engine.math.Camera

/** Moves the camera from input state. */
class CameraController(
    private val camera: Camera,
    private val input: InputState,
) {
    /** Updates camera movement from input. */
    fun update(mouseCaptured: Boolean) {
        if (!input.isCursorLocked) return

        input.updateMouse(camera, !mouseCaptured)
    }
}
