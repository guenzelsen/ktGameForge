package io.github.guenzelsen.ktGameForge.animation

/** A named marker that fires when playback passes [time] seconds. */
data class ClipEvent(
    val time: Float = 0f,
    val name: String = "",
)
