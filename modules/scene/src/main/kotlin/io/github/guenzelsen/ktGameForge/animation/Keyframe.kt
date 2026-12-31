package io.github.guenzelsen.ktGameForge.animation

/**
 * One sample on a track at [time] seconds. [value] holds three numbers for position and scale, or a quaternion
 * (x, y, z, w) for rotation. [interpolation] applies from this key to the next.
 */
data class Keyframe(
    val time: Float = 0f,
    val value: List<Float> = emptyList(),
    val interpolation: Interpolation = Interpolation.LINEAR,
)
