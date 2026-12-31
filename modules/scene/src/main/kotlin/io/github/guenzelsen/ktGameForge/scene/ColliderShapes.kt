package io.github.guenzelsen.ktGameForge.scene

/**
 * Collider shapes stored in scene files. A [RAMP] is its half-extents box with the top cut by a plane that rises
 * from the low edge at local -x (height -halfExtents.y) to the high edge at local +x (height +halfExtents.y).
 */
object ColliderShapes {
    const val BOX = "box"
    const val RAMP = "ramp"
    val ALL = setOf(BOX, RAMP)
}
