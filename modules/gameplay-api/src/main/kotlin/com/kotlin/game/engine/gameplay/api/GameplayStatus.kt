package com.kotlin.game.engine.gameplay.api

/** Read access to the state of the running game rules, for the HUD, the application, and tests. */
interface GameplayStatus {
    /** Whether the player reached the exit after solving the puzzles. */
    val completed: Boolean

    /** Whether any pressure plate is currently pressed. */
    val plateActive: Boolean

    /** World x, y, z of the last reached checkpoint, or null. */
    val checkpointSpawn: List<Float>?

    /** Object id of the last reached checkpoint, or null. */
    val checkpointId: String?

    /** The current authored instruction, or the legacy demo instruction. */
    fun objective(): String

    /** Carries the reached checkpoint through a fresh puzzle snapshot. */
    fun restoreCheckpoint(
        spawn: List<Float>,
        checkpointId: String?,
    )
}
