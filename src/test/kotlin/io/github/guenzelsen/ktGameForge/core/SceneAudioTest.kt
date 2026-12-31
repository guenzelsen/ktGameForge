package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.math.Camera
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.ComponentTypes
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.Scene
import io.github.guenzelsen.ktGameForge.testing.FakeAudioOutput
import org.joml.Vector3f
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SceneAudioTest {
    private val scene = Scene()
    private val audio = FakeAudioOutput()
    private val camera = Camera(1, 1)
    private val sceneAudio = SceneAudio(scene, audio)

    private fun source(
        sound: String? = "hum.wav",
        loop: Boolean = true,
    ) = GameObject(null).also {
        it.setComponents(listOf(ComponentFile(type = ComponentTypes.SOUND_SOURCE, sound = sound, loop = loop, range = 9f)))
        scene.add(it)
    }

    private fun frame(
        running: Boolean = true,
        editing: Boolean = false,
        ringOut: Boolean = false,
    ) = sceneAudio.update(editing, running, camera, ringOut)

    private fun music(track: String?) {
        scene.settings = scene.settings.copy(music = track)
    }

    @Test
    fun `the listener follows the camera and a source follows its object`() {
        val emitter = source()
        emitter.transform.position.set(4f, 0f, 0f)
        camera.position.set(1f, 2f, 3f)
        frame()
        emitter.transform.position.x = 6f
        frame()
        assertEquals(Vector3f(1f, 2f, 3f), audio.listener)
        assertEquals(1, audio.sounds.size)
        assertEquals(
            9f,
            audio.sounds
                .single()
                .request.range,
        )
        assertEquals(Vector3f(6f, 0f, 0f), audio.sounds.single().position)
    }

    @Test
    fun `pausing stops effects and keeps the music, and resuming restarts loops only`() {
        music("calm.wav")
        source()
        source("bang.wav", loop = false)
        frame()
        frame(running = false)
        assertEquals(emptyList(), audio.playing)
        assertEquals("calm.wav", audio.music)
        frame()
        assertEquals(listOf("hum.wav"), audio.playing.map { it.request.reference })
        assertEquals(listOf("calm.wav"), audio.musicStarts)
    }

    @Test
    fun `a level-complete screen silences sources but lets other effects finish`() {
        source()
        frame()
        frame(running = false, ringOut = true)
        assertEquals(emptyList(), audio.playing)
        assertEquals(0, audio.stops)
    }

    @Test
    fun `a removed or edited source stops or restarts`() {
        val emitter = source()
        frame()
        val component = emitter.components.single()
        component.config = component.config.copy(sound = "other.wav")
        frame()
        assertEquals(listOf("other.wav"), audio.playing.map { it.request.reference })
        scene.gameObjects.clear()
        frame()
        assertEquals(emptyList(), audio.playing)
    }

    @Test
    fun `a broken or unset source is not retried`() {
        audio.broken.add("hum.wav")
        source()
        source(null)
        frame()
        frame()
        assertEquals(listOf("hum.wav"), audio.attempts)
    }

    @Test
    fun `a loop waits for a free voice`() {
        audio.voices = 1
        val first = source("first.wav")
        source("second.wav")
        frame()
        assertEquals(1, audio.playing.size)
        val waiting =
            listOf("first.wav", "second.wav").single {
                it !=
                    audio.playing
                        .single()
                        .request.reference
            }
        scene.gameObjects.removeIf { (it === first) == (waiting == "second.wav") }
        frame()
        assertEquals(listOf(waiting), audio.playing.map { it.request.reference })
    }

    @Test
    fun `a sound that plays once also waits for a free voice, but only plays once`() {
        audio.voices = 0
        source("bang.wav", loop = false)
        frame()
        audio.voices = 1
        frame()
        audio.sounds.single().playing = false
        frame()
        assertEquals(listOf("bang.wav"), audio.played)
    }

    @Test
    fun `a broken source is tried once more after a pause`() {
        audio.broken.add("hum.wav")
        source()
        frame()
        frame(running = false)
        frame()
        frame()
        assertEquals(2, audio.attempts.size)
        audio.broken.clear()
        frame(running = false)
        frame()
        assertEquals(1, audio.playing.size)
    }

    @Test
    fun `a loop plays only within its range`() {
        val emitter = source()
        emitter.transform.position.set(50f, 0f, 0f)
        frame()
        assertEquals(emptyList(), audio.attempts)
        camera.position.set(45f, 0f, 0f)
        frame()
        assertEquals(1, audio.playing.size)
        camera.position.set(40.5f, 0f, 0f)
        frame()
        assertEquals(1, audio.playing.size)
        camera.position.set(0f, 0f, 0f)
        frame()
        assertEquals(emptyList(), audio.playing)
    }

    @Test
    fun `an edited scene plays nothing`() {
        music("calm.wav")
        source()
        frame()
        frame(running = false, editing = true)
        assertNull(audio.music)
        assertEquals(emptyList(), audio.playing)
    }
}
