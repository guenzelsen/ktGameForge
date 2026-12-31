package io.github.guenzelsen.ktGameForge.math

import org.joml.Vector3f

/** A world-space ray with origin and direction. */
data class Ray(
    val origin: Vector3f,
    val direction: Vector3f,
)
