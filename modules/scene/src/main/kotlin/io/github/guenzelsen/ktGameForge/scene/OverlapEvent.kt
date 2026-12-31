package io.github.guenzelsen.ktGameForge.scene

/** Published on [Scene.events] when two colliders start or stop overlapping. */
sealed interface OverlapEvent {
    val a: GameObject
    val b: GameObject

    /** The objects started overlapping. */
    data class Began(
        override val a: GameObject,
        override val b: GameObject,
    ) : OverlapEvent

    /** The objects stopped overlapping. */
    data class Ended(
        override val a: GameObject,
        override val b: GameObject,
    ) : OverlapEvent
}
