package io.github.guenzelsen.ktGameForge.audio

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertTrue

class SoundDecoderTest {
    @TempDir
    lateinit var folder: Path

    @Test
    fun `WAV samples are read and stereo is downmixed`() {
        val file = WavFixtures.write(folder.resolve("a.wav"), 2, shortArrayOf(100, 300, -200, -400))
        val sound = SoundDecoder.decode(file)
        assertEquals(2, sound.channels)
        assertEquals(8000, sound.sampleRate)
        assertContentEquals(shortArrayOf(200, -300), sound.mono().samples)
    }

    @Test
    fun `Ogg Vorbis is decoded`() {
        val file = folder.resolve("tone.ogg")
        javaClass.getResourceAsStream("/tone.ogg")!!.use { Files.copy(it, file) }
        val sound = SoundDecoder.decode(file)
        assertEquals(2, sound.channels)
        assertEquals(22050, sound.sampleRate)
        assertTrue(sound.samples.any { it != 0.toShort() })
    }

    @Test
    fun `damaged and unsupported files are rejected`() {
        assertFails { SoundDecoder.decode(Files.writeString(folder.resolve("bad.ogg"), "not a sound")) }
        assertFails { SoundDecoder.decode(Files.writeString(folder.resolve("bad.wav"), "not a sound")) }
        assertFails { SoundDecoder.decode(WavFixtures.write(folder.resolve("surround.wav"), 4, ShortArray(8) { 1 })) }
    }
}
