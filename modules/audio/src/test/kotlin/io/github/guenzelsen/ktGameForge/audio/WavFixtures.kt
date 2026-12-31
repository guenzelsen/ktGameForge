package io.github.guenzelsen.ktGameForge.audio

import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Path
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem

/** Writes small 16-bit WAV files for the audio tests. */
object WavFixtures {
    fun write(
        target: Path,
        channels: Int,
        samples: ShortArray,
    ): Path {
        val bytes = ByteBuffer.allocate(samples.size * Short.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        samples.forEach(bytes::putShort)
        val format = AudioFormat(8000f, 16, channels, true, false)
        AudioInputStream(ByteArrayInputStream(bytes.array()), format, (samples.size / channels).toLong()).use {
            AudioSystem.write(it, AudioFileFormat.Type.WAVE, target.toFile())
        }
        return target
    }
}
