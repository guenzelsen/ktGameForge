package io.github.guenzelsen.ktGameForge.controls

import org.joml.Vector2f
import kotlin.math.hypot

/** Removes the drift of a resting gamepad stick. */
object StickDeadZone {
    private const val INNER = 0.18f
    private const val OUTER = 0.95f

    /**
     * Zero inside the inner radius, then rising from 0 to a length of 1 at the outer radius in the stick's direction, so
     * slow movement stays possible and worn sticks still reach full speed.
     */
    fun apply(
        x: Float,
        y: Float,
    ): Vector2f {
        val length = hypot(x, y)
        if (length <= INNER) return Vector2f()
        val scaled = ((length - INNER) / (OUTER - INNER)).coerceAtMost(1f)
        return Vector2f(x, y).mul(scaled / length)
    }
}
