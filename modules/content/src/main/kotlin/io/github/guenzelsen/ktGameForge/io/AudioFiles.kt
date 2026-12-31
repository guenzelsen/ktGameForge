package io.github.guenzelsen.ktGameForge.io

import org.lwjgl.stb.STBVorbis
import org.lwjgl.stb.STBVorbisInfo
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path
import javax.sound.sampled.AudioSystem

/** Recognizes and checks the sound formats a project may contain, without needing an audio device. */
object AudioFiles {
    private val EXTENSIONS = setOf("wav", "ogg")
    private const val OGG_EXTENSION = "ogg"
    private const val MAXIMUM_CHANNELS = 2

    /** Whether [name] has a supported sound extension. */
    fun isAudio(name: String) = extension(name) in EXTENSIONS

    /** Reads the sound's format; throws [IllegalArgumentException] when the file cannot be played. */
    fun inspect(path: Path): AudioInfo {
        val info =
            try {
                if (extension(path.fileName.toString()) == OGG_EXTENSION) ogg(path) else wav(path)
            } catch (error: javax.sound.sampled.UnsupportedAudioFileException) {
                throw IllegalArgumentException("Not a readable WAV file: ${path.fileName}", error)
            }
        require(info.channels in 1..MAXIMUM_CHANNELS) { "Only mono and stereo sounds are supported: ${path.fileName}" }
        require(info.seconds > 0f) { "Sound has no samples: ${path.fileName}" }
        return info
    }

    private fun extension(name: String) = name.substringAfterLast('.', "").lowercase()

    private fun wav(path: Path): AudioInfo =
        AudioSystem.getAudioInputStream(path.toFile()).use {
            // Counted, because the length in the header is wrong for cut-off and streamed files.
            val frames = it.transferTo(OutputStream.nullOutputStream()) / it.format.frameSize
            AudioInfo(it.format.channels, it.format.sampleRate.toInt(), frames / it.format.frameRate)
        }

    private fun ogg(path: Path): AudioInfo {
        val bytes = Files.readAllBytes(path)
        val data = MemoryUtil.memAlloc(bytes.size).put(bytes).flip()
        try {
            MemoryStack.stackPush().use { stack ->
                val decoder = STBVorbis.stb_vorbis_open_memory(data, stack.mallocInt(1), null)
                require(decoder != 0L) { "Not an Ogg Vorbis file: ${path.fileName}" }
                try {
                    val info = STBVorbisInfo.malloc(stack)
                    STBVorbis.stb_vorbis_get_info(decoder, info)
                    val samples = STBVorbis.stb_vorbis_stream_length_in_samples(decoder)
                    return AudioInfo(info.channels(), info.sample_rate(), samples.toFloat() / info.sample_rate())
                } finally {
                    STBVorbis.stb_vorbis_close(decoder)
                }
            }
        } finally {
            MemoryUtil.memFree(data)
        }
    }
}
