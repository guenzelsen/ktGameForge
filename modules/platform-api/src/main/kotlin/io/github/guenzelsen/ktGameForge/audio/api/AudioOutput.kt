package io.github.guenzelsen.ktGameForge.audio.api

import org.joml.Vector3f

/**
 * Plays sound effects and one music track; the engine core talks to audio only through this interface. A sound is
 * named by an asset reference: a bundled classpath path or a project `asset:` ID. Calls never throw; problems are
 * reported through [error].
 */
interface AudioOutput : AutoCloseable {
    /** Starts an effect. */
    fun play(request: SoundRequest): PlayResult

    /** Loops [reference] as the music track. The track already playing carries on; null ends the music. */
    fun playMusic(reference: String?)

    /** Stops every effect and forgets their failures. The music keeps playing. */
    fun stopEffects()

    /** Sets the volume of [group] between 0 and 1. */
    fun setVolume(
        group: VolumeGroup,
        volume: Float,
    )

    /** Places the listener that positional sounds are heard from. */
    fun setListener(
        position: Vector3f,
        forward: Vector3f,
        up: Vector3f,
    )

    /**
     * Why something is silent, or null when playback works. A failed effect counts until it plays or effects are stopped,
     * failed music until the track changes, and a missing or lost device for good.
     */
    val error: String?
}
