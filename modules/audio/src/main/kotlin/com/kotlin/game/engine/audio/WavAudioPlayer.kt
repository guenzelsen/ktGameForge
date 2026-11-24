package com.kotlin.game.engine.audio

import com.kotlin.game.engine.audio.api.AudioOutput
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip

/** Small WAV effect player. A missing audio device never prevents playing the level. */
class WavAudioPlayer : AudioOutput {
    private val clips = mutableMapOf<String, Clip>()
    override var error: String? = null
        private set

    /** Starts playback of a classpath audio asset. */
    override fun play(path: String) {
        try {
            val clip =
                clips.getOrPut(path) {
                    val resource = requireNotNull(javaClass.getResource("/$path")) { "Missing audio '$path'" }
                    val created = AudioSystem.getClip()
                    try {
                        AudioSystem.getAudioInputStream(resource).use { created.open(it) }
                        created
                    } catch (
                        e: Exception,
                    ) {
                        created.close()
                        throw e
                    }
                }
            clip.stop()
            clip.framePosition = 0
            clip.start()
        } catch (e: Exception) {
            error = "Audio unavailable: ${e.message}"
        }
    }

    /** Stops all currently playing audio clips. */
    override fun stop() {
        clips.values.forEach { it.stop() }
    }

    override fun close() {
        clips.values.forEach { it.close() }
        clips.clear()
    }
}
