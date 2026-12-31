package io.github.guenzelsen.ktGameForge.audio.api

import org.joml.Vector3f

/**
 * One effect to play. With a [position] the sound comes from that world point: it pans with the listener and fades to
 * silence at [range]. Without one it plays unchanged in both ears.
 */
data class SoundRequest(
    val reference: String,
    val position: Vector3f? = null,
    val volume: Float = 1f,
    val range: Float = DEFAULT_RANGE,
    val loop: Boolean = false,
) {
    companion object {
        const val DEFAULT_RANGE = 20f
    }
}
