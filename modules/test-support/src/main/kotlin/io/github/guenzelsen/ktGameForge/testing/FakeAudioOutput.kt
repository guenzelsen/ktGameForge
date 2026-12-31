package io.github.guenzelsen.ktGameForge.testing

import io.github.guenzelsen.ktGameForge.audio.api.AudioOutput
import io.github.guenzelsen.ktGameForge.audio.api.PlayResult
import io.github.guenzelsen.ktGameForge.audio.api.SoundHandle
import io.github.guenzelsen.ktGameForge.audio.api.SoundRequest
import io.github.guenzelsen.ktGameForge.audio.api.VolumeGroup
import org.joml.Vector3f

/** An [AudioOutput] that records requests instead of playing them. */
class FakeAudioOutput : AudioOutput {
    /** One started effect; tests read or change [playing] to act as the device. */
    class Sound(
        val request: SoundRequest,
    ) : SoundHandle {
        override var playing = true
        var position: Vector3f? = request.position?.let(::Vector3f)

        override fun moveTo(position: Vector3f) {
            this.position = Vector3f(position)
        }

        override fun stop() {
            playing = false
        }
    }

    val sounds = mutableListOf<Sound>()
    val played: List<String> get() = sounds.map { it.request.reference }
    val playing: List<Sound> get() = sounds.filter { it.playing }

    /** The current music track, and every track started. */
    var music: String? = null
        private set
    val musicStarts = mutableListOf<String>()
    val volumes = mutableMapOf<VolumeGroup, Float>()
    var listener: Vector3f? = null
        private set
    var stops = 0
        private set
    override var error: String? = null

    /** References that fail to play, like a missing file. */
    val broken = mutableSetOf<String>()
    val attempts = mutableListOf<String>()

    /** How many effects can play at once, like the sources of a device. */
    var voices = Int.MAX_VALUE

    override fun play(request: SoundRequest): PlayResult {
        attempts.add(request.reference)
        if (request.reference in broken) return PlayResult.Failed("Could not play '${request.reference}'")
        if (playing.size >= voices) return PlayResult.Busy
        return PlayResult.Started(Sound(request).also(sounds::add))
    }

    override fun playMusic(reference: String?) {
        if (reference == music) return
        music = reference
        reference?.let(musicStarts::add)
    }

    override fun stopEffects() {
        stops++
        sounds.forEach { it.stop() }
    }

    override fun setVolume(
        group: VolumeGroup,
        volume: Float,
    ) {
        volumes[group] = volume
    }

    override fun setListener(
        position: Vector3f,
        forward: Vector3f,
        up: Vector3f,
    ) {
        listener = Vector3f(position)
    }

    override fun close() = Unit
}
