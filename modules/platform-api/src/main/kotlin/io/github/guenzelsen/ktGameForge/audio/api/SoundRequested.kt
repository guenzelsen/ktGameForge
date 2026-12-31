package io.github.guenzelsen.ktGameForge.audio.api

/** Published on a scene's event bus when gameplay wants a sound played. */
data class SoundRequested(
    val sound: SoundRequest,
)
