package io.github.guenzelsen.ktGameForge.animation

/** How a keyframe blends toward the next one. */
enum class Interpolation {
    /** Blends linearly (spherical for rotations). */
    LINEAR,

    /** Holds the value until the next keyframe. */
    STEP,
}
