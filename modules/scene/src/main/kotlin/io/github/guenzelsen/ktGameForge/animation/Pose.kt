package io.github.guenzelsen.ktGameForge.animation

import org.joml.Vector3f

/** Sampled local transform of one track; a null channel means the track does not animate it. Rotation is Euler XYZ degrees. */
class Pose(
    val position: Vector3f?,
    val rotation: Vector3f?,
    val scale: Vector3f?,
)
