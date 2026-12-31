package io.github.guenzelsen.ktGameForge.input.api

/**
 * Raw stick positions in -1..1 with no dead zone applied. Positive x is right and positive y is down, as GLFW reports
 * them.
 */
data class GamepadSticks(
    val leftX: Float = 0f,
    val leftY: Float = 0f,
    val rightX: Float = 0f,
    val rightY: Float = 0f,
)
