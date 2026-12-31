package io.github.guenzelsen.ktGameForge.physics.api

import org.joml.Vector3f

/** The player's requested walk velocity in world units per second, and a jump request consumed by the next step. */
class MoveIntent {
    val walk = Vector3f()
    var jumpRequested = false
}
