package io.github.guenzelsen.ktGameForge.audio.api

import org.joml.Vector3f

/** Controls one playing effect. Calls on a finished or stopped sound do nothing. */
interface SoundHandle {
    /** False once the sound has finished or was stopped. */
    val playing: Boolean

    /** Moves a positional sound. */
    fun moveTo(position: Vector3f)

    /** Ends the sound. */
    fun stop()
}
