package io.github.guenzelsen.ktGameForge.sample

import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Path
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Synthesizes the sample project's own sounds, the same on every run. */
object SampleSounds {
    private const val RATE = 22_050
    private const val AMPLITUDE = 32_000
    private const val NOISE_SEED = 7

    /** A grinding stone rumble, long enough to walk away from while it plays. */
    fun door(target: Path) {
        val random = Random(NOISE_SEED)
        var smoothed = 0.0
        write(target, 3.0) { time ->
            // Low-passed noise sounds like stone rather than hiss.
            smoothed += 0.08 * (random.nextDouble(-1.0, 1.0) - smoothed)
            fade(time, 3.0, 0.15) * (1.8 * smoothed + 0.25 * wave(55.0, time))
        }
    }

    /** A steady hum that loops without a click: every frequency completes whole cycles in its length. */
    fun hum(target: Path) {
        write(target, 2.0) { time -> 0.3 * wave(220.0, time) + 0.15 * wave(331.0, time) + 0.08 * wave(440.0, time) * wave(1.5, time) }
    }

    /** A quiet arpeggio over [notes], one every [noteSeconds], as looping level music. */
    fun music(
        target: Path,
        notes: List<Double>,
        noteSeconds: Double,
    ) {
        write(target, notes.size * noteSeconds) { time ->
            val note = notes[min((time / noteSeconds).toInt(), notes.lastIndex)]
            val since = time % noteSeconds
            val pluck = fade(since, noteSeconds, 0.02) * exp(-3.0 * since)
            0.22 * pluck * (wave(note, since) + 0.3 * wave(note * 2, since)) + 0.05 * wave(notes.first() / 2, time)
        }
    }

    private fun wave(
        frequency: Double,
        time: Double,
    ) = sin(2 * PI * frequency * time)

    private fun fade(
        time: Double,
        length: Double,
        edge: Double,
    ) = min(1.0, min(time, length - time) / edge).coerceAtLeast(0.0)

    private fun write(
        target: Path,
        seconds: Double,
        sample: (Double) -> Double,
    ) {
        val count = (seconds * RATE).toInt()
        val bytes = ByteBuffer.allocate(count * Short.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        repeat(count) { bytes.putShort((sample(it.toDouble() / RATE).coerceIn(-1.0, 1.0) * AMPLITUDE).toInt().toShort()) }
        val format = AudioFormat(RATE.toFloat(), 16, 1, true, false)
        AudioInputStream(ByteArrayInputStream(bytes.array()), format, count.toLong()).use {
            AudioSystem.write(it, AudioFileFormat.Type.WAVE, target.toFile())
        }
    }
}
