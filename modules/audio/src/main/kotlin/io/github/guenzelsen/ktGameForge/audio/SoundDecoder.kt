package io.github.guenzelsen.ktGameForge.audio

import org.lwjgl.stb.STBVorbis
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem

/** Decodes WAV (through the JDK) and Ogg Vorbis (through STB) files into memory. Needs no audio device. */
object SoundDecoder {
    private const val OGG_EXTENSION = "ogg"
    private const val SAMPLE_BITS = 16
    private const val MAXIMUM_CHANNELS = 2

    /** Reads the whole file; throws when it is damaged, unsupported or has more than two channels. */
    fun decode(path: Path): PcmSound {
        val sound =
            if (path.fileName
                    .toString()
                    .substringAfterLast('.')
                    .equals(OGG_EXTENSION, true)
            ) {
                ogg(path)
            } else {
                wav(path)
            }
        require(sound.channels in 1..MAXIMUM_CHANNELS) { "Only mono and stereo sounds are supported: ${path.fileName}" }
        require(sound.samples.isNotEmpty()) { "Sound has no samples: ${path.fileName}" }
        return sound
    }

    private fun wav(path: Path): PcmSound =
        AudioSystem.getAudioInputStream(path.toFile()).use { source ->
            val format = source.format
            val target = AudioFormat(format.sampleRate, SAMPLE_BITS, format.channels, true, false)
            val bytes = AudioSystem.getAudioInputStream(target, source).use { it.readAllBytes() }
            val samples = ShortArray(bytes.size / Short.SIZE_BYTES)
            ByteBuffer
                .wrap(bytes)
                .order(ByteOrder.LITTLE_ENDIAN)
                .asShortBuffer()
                .get(samples)
            PcmSound(samples, format.channels, format.sampleRate.toInt())
        }

    /** STB reads from memory, so paths with any characters work. */
    private fun ogg(path: Path): PcmSound {
        val bytes = Files.readAllBytes(path)
        val data = MemoryUtil.memAlloc(bytes.size).put(bytes).flip()
        try {
            MemoryStack.stackPush().use { stack ->
                val channels = stack.mallocInt(1)
                val sampleRate = stack.mallocInt(1)
                val decoded =
                    requireNotNull(STBVorbis.stb_vorbis_decode_memory(data, channels, sampleRate)) {
                        "Not an Ogg Vorbis file: ${path.fileName}"
                    }
                try {
                    val samples = ShortArray(decoded.remaining())
                    decoded.get(samples)
                    return PcmSound(samples, channels[0], sampleRate[0])
                } finally {
                    MemoryUtil.memFree(decoded)
                }
            }
        } finally {
            MemoryUtil.memFree(data)
        }
    }
}
