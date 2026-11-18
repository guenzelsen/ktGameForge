package com.kotlin.game.engine.audio.api

/** Plays sound effects; the engine core talks to audio only through this interface. */
interface AudioOutput : AutoCloseable {
    /** Plays the bundled sound at classpath [path]. */
    fun play(path: String)

    /** Stops all playing sounds. */
    fun stop()

    /** The last audio failure, or null when playback works. */
    val error: String?
}
