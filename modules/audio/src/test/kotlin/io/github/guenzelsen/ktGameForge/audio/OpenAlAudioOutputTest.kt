package io.github.guenzelsen.ktGameForge.audio

import io.github.guenzelsen.ktGameForge.audio.api.PlayResult
import io.github.guenzelsen.ktGameForge.audio.api.SoundRequest
import io.github.guenzelsen.ktGameForge.audio.api.VolumeGroup
import org.joml.Vector3f
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Runs against OpenAL Soft's silent backend, which the Gradle test task selects. */
class OpenAlAudioOutputTest {
    @TempDir
    lateinit var folder: Path

    private fun output() =
        OpenAlAudioOutput { name ->
            val file = folder.resolve(name)
            if (name == "missing.wav") error("Missing '$name'")
            WavFixtures.write(file, 2, ShortArray(16_000) { (it % 100).toShort() })
        }

    /** Plays the files as they are on disk. */
    private fun outputOfFiles() = OpenAlAudioOutput(folder::resolve)

    private fun write(
        name: String,
        samples: Int = 16_000,
    ) = WavFixtures.write(folder.resolve(name), 2, ShortArray(samples) { (it % 100).toShort() })

    private fun started(result: PlayResult) = assertIs<PlayResult.Started>(result).handle

    @Test
    fun `effects play, loop and stop`() {
        output().use { audio ->
            assertTrue(audio.available, audio.error.orEmpty())
            val loop = started(audio.play(SoundRequest("loop.wav", Vector3f(1f, 0f, 0f), loop = true)))
            assertTrue(loop.playing)
            loop.moveTo(Vector3f(5f, 0f, 0f))
            audio.stopEffects()
            assertFalse(loop.playing)
            loop.moveTo(Vector3f())
            loop.stop()
            assertNull(audio.error)
        }
    }

    @Test
    fun `a sound that cannot be loaded is reported instead of thrown`() {
        output().use { audio ->
            assertIs<PlayResult.Failed>(audio.play(SoundRequest("missing.wav")))
            audio.playMusic("missing.wav")
            assertTrue("missing.wav" in audio.error.orEmpty())
        }
    }

    @Test
    fun `a failure is forgotten once the sound plays, effects stop or the track changes`() {
        outputOfFiles().use { audio ->
            audio.play(SoundRequest("a.wav"))
            write("b.wav")
            started(audio.play(SoundRequest("b.wav")))
            assertTrue("a.wav" in audio.error.orEmpty())
            write("a.wav")
            started(audio.play(SoundRequest("a.wav")))
            assertNull(audio.error)
            audio.play(SoundRequest("missing.wav"))
            audio.stopEffects()
            assertNull(audio.error)
            audio.playMusic("missing.wav")
            audio.stopEffects()
            assertTrue("missing.wav" in audio.error.orEmpty())
            audio.playMusic("a.wav")
            assertNull(audio.error)
        }
    }

    @Test
    fun `the full-volume distance stays within short ranges`() {
        output().use { audio ->
            assertEquals(0.5f, audio.referenceDistance(1f))
            assertEquals(2f, audio.referenceDistance(20f))
            assertTrue(audio.referenceDistance(0f) > 0f)
        }
    }

    @Test
    fun `running out of sources is temporary and not an error`() {
        write("loop.wav")
        write("music.wav")
        outputOfFiles().use { audio ->
            val request = SoundRequest("loop.wav", loop = true)
            val playing = generateSequence { (audio.play(request) as? PlayResult.Started)?.handle }.take(10_000).toList()
            assertTrue(playing.size < 10_000)
            assertEquals(PlayResult.Busy, audio.play(request))
            audio.playMusic("music.wav")
            assertEquals(1, audio.bufferCount)
            assertNull(audio.error)
            playing.first().stop()
            audio.playMusic("music.wav")
            assertEquals(2, audio.bufferCount)
        }
    }

    @Test
    fun `running out of memory is reported instead of thrown`() {
        OpenAlAudioOutput { throw OutOfMemoryError("too large") }.use { audio ->
            audio.playMusic("music.wav")
            assertTrue("too large" in audio.error.orEmpty())
            assertIs<PlayResult.Failed>(audio.play(SoundRequest("effect.wav")))
        }
    }

    @Test
    fun `outdated files and ended music are dropped from memory`() {
        write("a.wav")
        outputOfFiles().use { audio ->
            val old = started(audio.play(SoundRequest("a.wav", loop = true)))
            write("a.wav", samples = 8_000)
            val new = started(audio.play(SoundRequest("a.wav", loop = true)))
            assertTrue(old.playing)
            assertEquals(2, audio.bufferCount)
            old.stop()
            assertEquals(1, audio.bufferCount)
            assertTrue(new.playing)
            write("calm.wav")
            audio.playMusic("calm.wav")
            assertEquals(2, audio.bufferCount)
            audio.playMusic(null)
            assertEquals(1, audio.bufferCount)
        }
    }

    @Test
    fun `a lost device ends playback with a lasting reason`() {
        output().use { audio ->
            val loop = started(audio.play(SoundRequest("loop.wav", loop = true)))
            audio.playMusic("music.wav")
            audio.setListener(Vector3f(), Vector3f(0f, 0f, -1f), Vector3f(0f, 1f, 0f))
            assertTrue(audio.available)
            audio.loseDevice()
            assertFalse(loop.playing)
            assertFalse(audio.available)
            assertIs<PlayResult.Failed>(audio.play(SoundRequest("loop.wav")))
            audio.playMusic("other.wav")
            audio.stopEffects()
            assertTrue("disconnected" in audio.error.orEmpty())
        }
    }

    @Test
    fun `master scales the effect and music volumes`() {
        output().use { audio ->
            audio.setVolume(VolumeGroup.MASTER, 0.5f)
            audio.setVolume(VolumeGroup.MUSIC, 0.5f)
            audio.playMusic("music.wav")
            assertEquals(0.25f, audio.gain(1f, VolumeGroup.MUSIC))
            assertEquals(0.4f, audio.gain(0.8f, VolumeGroup.EFFECTS))
        }
    }
}
