package io.github.guenzelsen.ktGameForge.graphics.port

import org.joml.Matrix4f
import org.joml.Vector3f

/** One authored light before shading values are derived: kind, world transform, sRGB colour, intensity, and range. */
data class LightSource(
    val directional: Boolean,
    /** Local-to-world transform; the light shines along its local -Z axis. */
    val world: Matrix4f,
    /** sRGB-encoded colour. */
    val color: Vector3f,
    val intensity: Float,
    val range: Float,
)
