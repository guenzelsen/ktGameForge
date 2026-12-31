package io.github.guenzelsen.ktGameForge.audio

import io.github.guenzelsen.ktGameForge.audio.api.AudioOutput
import io.github.guenzelsen.ktGameForge.audio.api.PlayResult
import io.github.guenzelsen.ktGameForge.audio.api.SoundHandle
import io.github.guenzelsen.ktGameForge.audio.api.SoundRequest
import io.github.guenzelsen.ktGameForge.audio.api.VolumeGroup
import org.joml.Vector3f
import org.lwjgl.openal.AL10
import org.lwjgl.system.MemoryUtil
import java.nio.file.Files
import java.nio.file.Path

/**
 * [AudioOutput] on OpenAL. A missing device or library leaves every call without effect and explains why in [error].
 * Files are decoded whole on first use and decoded again when they change on disk.
 *
 * @param resolve turns an asset reference into the file to decode; it may throw for unknown references.
 */
class OpenAlAudioOutput(
    private val resolve: (String) -> Path,
) : AudioOutput {
    private data class BufferKey(
        val file: Path,
        val modified: Long,
        val size: Long,
        val mono: Boolean,
    )

    private inner class Voice(
        val source: Int,
        val buffer: Int,
        val volume: Float,
    ) : SoundHandle {
        var released = false

        override val playing: Boolean
            get() = !released && AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) == AL10.AL_PLAYING

        override fun moveTo(position: Vector3f) {
            if (!released) AL10.alSource3f(source, AL10.AL_POSITION, position.x, position.y, position.z)
        }

        override fun stop() {
            release(this)
        }
    }

    private companion object {
        /** Full volume within this distance of a positional sound. */
        const val REFERENCE_DISTANCE = 2f

        /** The full-volume part of a range too short for [REFERENCE_DISTANCE]. */
        const val REFERENCE_SHARE = 0.5f

        /** Keeps the fade defined: OpenAL does not attenuate when the reference and maximum distances are equal. */
        const val MINIMUM_RANGE = 0.01f
        const val DEVICE_LOST = "Audio device disconnected. Restart to hear sound again."
    }

    private var deviceError: String? = null
    private var musicError: String? = null
    private val effectErrors = LinkedHashMap<String, String>()

    override val error: String? get() = deviceError ?: musicError ?: effectErrors.values.lastOrNull()

    private val device: OpenAlDevice? =
        try {
            OpenAlDevice()
        } catch (failure: Throwable) {
            // Throwable: a missing native library is a LinkageError.
            deviceError = "Audio unavailable: ${failure.message}"
            System.err.println(deviceError)
            null
        }

    private var lost = false
    private val buffers = HashMap<BufferKey, Int>()

    /** Buffers of outdated files and ended music that a voice may still be playing. */
    private val retired = HashSet<Int>()
    private val effects = ArrayList<Voice>()
    private var music: Voice? = null
    private var musicReference: String? = null
    private val volumes = VolumeGroup.entries.associateWith { 1f }.toMutableMap()

    /** True when a device is open and sounds can be heard. */
    val available: Boolean get() = device != null && !lost

    /** Decoded sounds held in memory. */
    internal val bufferCount: Int get() = buffers.size + retired.size

    override fun play(request: SoundRequest): PlayResult {
        if (!available) return PlayResult.Failed(deviceError.orEmpty())
        reclaim()
        val result =
            start(request.reference, request.volume, VolumeGroup.EFFECTS, request.loop, request.position != null) { source ->
                val position = request.position
                if (position == null) {
                    AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE)
                    AL10.alSourcef(source, AL10.AL_ROLLOFF_FACTOR, 0f)
                } else {
                    AL10.alSource3f(source, AL10.AL_POSITION, position.x, position.y, position.z)
                    AL10.alSourcef(source, AL10.AL_REFERENCE_DISTANCE, referenceDistance(request.range))
                    AL10.alSourcef(source, AL10.AL_MAX_DISTANCE, request.range.coerceAtLeast(MINIMUM_RANGE))
                }
            }
        effectErrors.remove(request.reference)
        when (result) {
            is PlayResult.Started -> effects.add(result.handle as Voice)
            is PlayResult.Failed -> effectErrors[request.reference] = result.reason
            PlayResult.Busy -> Unit
        }
        return result
    }

    /** How far a positional sound of [range] keeps its full volume; always short of the range, where it is silent. */
    internal fun referenceDistance(range: Float): Float = minOf(REFERENCE_DISTANCE, range.coerceAtLeast(MINIMUM_RANGE) * REFERENCE_SHARE)

    override fun playMusic(reference: String?) {
        if (reference == musicReference) return
        endMusic()
        // Remembered even when it fails, so a broken track is not decoded again every frame.
        musicReference = reference
        if (!available || reference == null) return
        val result =
            start(reference, 1f, VolumeGroup.MUSIC, loop = true, mono = false) { source ->
                AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE)
                AL10.alSourcef(source, AL10.AL_ROLLOFF_FACTOR, 0f)
            }
        when (result) {
            is PlayResult.Started -> music = result.handle as Voice
            is PlayResult.Failed -> musicError = result.reason
            // Forgotten, so the next call tries again.
            PlayResult.Busy -> musicReference = null
        }
    }

    /** Stops the track and drops its samples, which are large and rarely needed again soon. */
    private fun endMusic() {
        musicError = null
        val ended = music ?: return
        music = null
        release(ended)
        retire(listOf(ended.buffer))
    }

    override fun stopEffects() {
        effects.toList().forEach(::release)
        effectErrors.clear()
    }

    override fun setVolume(
        group: VolumeGroup,
        volume: Float,
    ) {
        volumes[group] = volume.coerceIn(0f, 1f)
        if (device == null) return
        effects.forEach { AL10.alSourcef(it.source, AL10.AL_GAIN, gain(it.volume, VolumeGroup.EFFECTS)) }
        music?.let { AL10.alSourcef(it.source, AL10.AL_GAIN, gain(it.volume, VolumeGroup.MUSIC)) }
    }

    override fun setListener(
        position: Vector3f,
        forward: Vector3f,
        up: Vector3f,
    ) {
        if (device == null || lost) return
        if (!device.connected) {
            loseDevice()
            return
        }
        AL10.alListener3f(AL10.AL_POSITION, position.x, position.y, position.z)
        AL10.alListenerfv(AL10.AL_ORIENTATION, floatArrayOf(forward.x, forward.y, forward.z, up.x, up.y, up.z))
    }

    /** Ends playback for good: the driver stops all sources of a disconnected device, and new ones would stay silent. */
    internal fun loseDevice() {
        stopEffects()
        endMusic()
        lost = true
        deviceError = DEVICE_LOST
        System.err.println(DEVICE_LOST)
    }

    /** The gain OpenAL applies to a source of [volume] in [group]; master scales it. */
    internal fun gain(
        volume: Float,
        group: VolumeGroup,
    ): Float = volume.coerceIn(0f, 1f) * volumes.getValue(group) * volumes.getValue(VolumeGroup.MASTER)

    private fun start(
        reference: String,
        volume: Float,
        group: VolumeGroup,
        loop: Boolean,
        mono: Boolean,
        place: (Int) -> Unit,
    ): PlayResult {
        AL10.alGetError()
        // Before the file is touched, so that asking again while all sources are taken stays cheap.
        val source = AL10.alGenSources()
        if (AL10.alGetError() != AL10.AL_NO_ERROR) return PlayResult.Busy
        return try {
            val buffer = buffer(reference, mono)
            AL10.alSourcei(source, AL10.AL_BUFFER, buffer)
            AL10.alSourcei(source, AL10.AL_LOOPING, if (loop) AL10.AL_TRUE else AL10.AL_FALSE)
            AL10.alSourcef(source, AL10.AL_GAIN, gain(volume, group))
            place(source)
            AL10.alSourcePlay(source)
            PlayResult.Started(Voice(source, buffer, volume))
        } catch (failure: Throwable) {
            // Throwable: a huge file can exhaust memory, and a missing decoder library is a LinkageError.
            AL10.alDeleteSources(source)
            PlayResult.Failed("Could not play '$reference': ${failure.message}")
        }
    }

    private fun buffer(
        reference: String,
        mono: Boolean,
    ): Int {
        val file = resolve(reference)
        val key = BufferKey(file, Files.getLastModifiedTime(file).toMillis(), Files.size(file), mono)
        retire(buffers.filterKeys { it.file == file && (it.modified != key.modified || it.size != key.size) }.values)
        return buffers.getOrPut(key) {
            val decoded = SoundDecoder.decode(file)
            upload(if (mono) decoded.mono() else decoded)
        }
    }

    /** Takes [unneeded] buffers out of the cache; each is deleted as soon as no voice plays it. */
    private fun retire(unneeded: Collection<Int>) {
        val ids = unneeded.toSet()
        buffers.values.removeAll(ids)
        retired.addAll(ids)
        deleteRetired()
    }

    private fun deleteRetired() {
        retired.removeAll { buffer ->
            val unused = buffer != music?.buffer && effects.none { it.buffer == buffer }
            if (unused) AL10.alDeleteBuffers(buffer)
            unused
        }
    }

    private fun upload(sound: PcmSound): Int {
        val samples = MemoryUtil.memAllocShort(sound.samples.size).put(sound.samples).flip()
        try {
            AL10.alGetError()
            val buffer = AL10.alGenBuffers()
            val format = if (sound.channels == 1) AL10.AL_FORMAT_MONO16 else AL10.AL_FORMAT_STEREO16
            AL10.alBufferData(buffer, format, samples, sound.sampleRate)
            if (AL10.alGetError() != AL10.AL_NO_ERROR) {
                AL10.alDeleteBuffers(buffer)
                error("The audio device rejected the sound data")
            }
            return buffer
        } finally {
            MemoryUtil.memFree(samples)
        }
    }

    /** Frees the sources of finished effects; a device only offers a limited number. */
    private fun reclaim() {
        effects.filterNot { it.playing }.forEach(::release)
    }

    private fun release(voice: Voice) {
        if (voice.released) return
        voice.released = true
        effects.remove(voice)
        AL10.alSourceStop(voice.source)
        AL10.alDeleteSources(voice.source)
        deleteRetired()
    }

    override fun close() {
        if (device == null) return
        stopEffects()
        endMusic()
        buffers.values.forEach(AL10::alDeleteBuffers)
        buffers.clear()
        device.close()
    }
}
