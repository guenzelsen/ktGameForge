package com.kotlin.game.engine.controls

import com.kotlin.game.engine.input.api.InputState
import com.kotlin.game.engine.kernel.FixedStepClock
import com.kotlin.game.engine.math.Camera

/** Turns the camera from mouse movement and the right gamepad stick while the cursor is captured. */
class CameraController(
    private val camera: Camera,
    private val input: InputState,
) {
    private companion object {
        const val STICK_DEGREES_PER_SECOND = 150f

        /** Longest frame the stick turns for, the same limit the simulation catches up to. */
        const val MAX_TURN_SECONDS = (FixedStepClock.STEP_SECONDS * FixedStepClock.MAX_CATCH_UP_STEPS).toFloat()
    }

    /** Updates camera rotation from input over [deltaTime] seconds. A slow frame turns the stick view only by the catch-up limit. */
    fun update(
        mouseCaptured: Boolean,
        deltaTime: Float,
    ) {
        if (!input.isCursorLocked) return

        input.updateMouse(camera, !mouseCaptured)
        val sticks = input.gamepadSticks
        val turnSeconds = deltaTime.coerceAtMost(MAX_TURN_SECONDS)
        val look = StickDeadZone.apply(sticks.rightX, sticks.rightY).mul(STICK_DEGREES_PER_SECOND * turnSeconds)
        camera.turn(look.x, look.y)
    }
}
