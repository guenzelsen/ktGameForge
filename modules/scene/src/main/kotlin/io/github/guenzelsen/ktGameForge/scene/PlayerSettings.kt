package io.github.guenzelsen.ktGameForge.scene

/**
 * Tunable player body and movement values stored in scene settings. The body is a vertical capsule: [radius] is the
 * radius of its rounded ends and sides, [height] is its total height from feet to top, and [eyeHeight] is the camera
 * height above the feet. Speeds are units per second and the slope limit is in degrees.
 */
data class PlayerSettings(
    val radius: Float = 0.25f,
    val height: Float = 1.8f,
    val eyeHeight: Float = 1.6f,
    val walkSpeed: Float = 5f,
    val jumpSpeed: Float = 8f,
    val slopeLimitDegrees: Float = 45f,
    val stepHeight: Float = 0.35f,
    val snapDistance: Float = 0.4f,
    val coyoteSeconds: Float = 0.1f,
    val pushSpeed: Float = 4f,
)
