package io.github.guenzelsen.ktGameForge.animation

/** Clip names that gameplay behaviors look for on an animator in place of their built-in motion. */
object ClipNames {
    /** Played forward when a door opens and backward when it closes. */
    const val OPEN = "open"

    /** Played by a moving platform. */
    const val MOVE = "move"

    /** Clips a behavior drives instead of playing on load. */
    val BEHAVIOR_DRIVEN = setOf(OPEN, MOVE)
}
