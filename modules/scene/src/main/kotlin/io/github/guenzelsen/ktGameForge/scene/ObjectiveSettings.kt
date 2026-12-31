package io.github.guenzelsen.ktGameForge.scene

/**
 * Text shown until the objective is solved. A [doorId] objective is solved while that door is open. Reaching the
 * checkpoint [checkpointId] solves this objective and every earlier one, which also covers rooms without a door
 * and keeps progress after a restart at that checkpoint. An objective with neither is solved only by the exit.
 */
data class ObjectiveSettings(
    val text: String,
    val doorId: String? = null,
    val checkpointId: String? = null,
)
