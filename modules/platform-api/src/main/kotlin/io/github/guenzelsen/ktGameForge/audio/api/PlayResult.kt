package io.github.guenzelsen.ktGameForge.audio.api

/** What became of a [SoundRequest]. */
sealed interface PlayResult {
    /** The sound plays and is controlled through [handle]. */
    data class Started(
        val handle: SoundHandle,
    ) : PlayResult

    /** Too many sounds are playing. The same request can succeed once others have ended. */
    data object Busy : PlayResult

    /** The sound cannot be played, and asking again will not help. */
    data class Failed(
        val reason: String,
    ) : PlayResult
}
