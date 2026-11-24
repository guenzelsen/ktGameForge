package com.kotlin.game.engine.audio.api

/** Published on a scene's event bus when gameplay wants the bundled sound at [path] played. */
data class SoundRequested(
    val path: String,
)
