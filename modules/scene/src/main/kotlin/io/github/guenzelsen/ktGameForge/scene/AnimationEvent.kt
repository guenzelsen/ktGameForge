package io.github.guenzelsen.ktGameForge.scene

/** Published when an animator passes a named clip event. */
data class AnimationEvent(
    val owner: GameObject,
    val clip: String,
    val name: String,
)
