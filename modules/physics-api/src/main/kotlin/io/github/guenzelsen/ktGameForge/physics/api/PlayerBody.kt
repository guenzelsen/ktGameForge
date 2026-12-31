package io.github.guenzelsen.ktGameForge.physics.api

import io.github.guenzelsen.ktGameForge.math.AABB
import org.joml.Vector3f

/** The simulated body of the player as seen by controls, gameplay, and the editor. */
interface PlayerBody {
    /** Eye position in world space; the camera follows it. */
    val position: Vector3f

    /** Whether the body stands on a walkable surface. */
    val grounded: Boolean

    /** Normal of the surface the body stands on. */
    val groundNormal: Vector3f

    /** What the player wants to do during the next step; set before the step, consumed by it. */
    val intent: MoveIntent

    /** The world-space box that encloses the body, used by triggers and checkpoints. */
    fun bounds(): AABB

    /** Places the eye at [point] and clears motion, contact, and jump state. */
    fun teleport(point: Vector3f)
}
