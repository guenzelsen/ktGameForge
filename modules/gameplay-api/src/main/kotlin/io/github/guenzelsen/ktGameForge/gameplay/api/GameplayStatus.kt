package io.github.guenzelsen.ktGameForge.gameplay.api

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

    /** The current authored instruction, or a generic one for scenes without objectives. */
    fun objective(): String

    /** Carries the reached checkpoint through a fresh puzzle snapshot. */
    fun restoreCheckpoint(
        spawn: List<Float>,
        checkpointId: String?,
    )

    /**
     * Restores progress from a checkpoint's object id alone, as a saved game does. Returns where to place the player, or
     * null, changing nothing, when the scene no longer has that checkpoint.
     */
    fun resumeAt(checkpointId: String): List<Float>?
}
