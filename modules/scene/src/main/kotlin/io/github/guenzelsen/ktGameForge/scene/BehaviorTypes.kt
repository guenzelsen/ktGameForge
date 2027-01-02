package io.github.guenzelsen.ktGameForge.scene

/** Built-in behavior names stored in scene files. */
object BehaviorTypes {
    const val PRESSURE_PLATE = "pressurePlate"
    const val DOOR = "door"
    const val EXIT = "exit"
    const val CHECKPOINT = "checkpoint"
    const val MOVING_PLATFORM = "movingPlatform"

    /** Every built-in name; a game cannot reuse them. */
    val BUILT_IN = setOf(PRESSURE_PLATE, DOOR, EXIT, CHECKPOINT, MOVING_PLATFORM)
}
