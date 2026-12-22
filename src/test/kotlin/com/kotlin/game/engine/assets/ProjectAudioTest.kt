package com.kotlin.game.engine.assets

import com.kotlin.game.engine.document.SceneFiles
import com.kotlin.game.engine.io.AudioFiles
import com.kotlin.game.engine.persistence.ProjectExports
import com.kotlin.game.engine.sample.SampleSounds
import com.kotlin.game.engine.scene.ComponentFile
import com.kotlin.game.engine.scene.ComponentTypes
import com.kotlin.game.engine.scene.ObjectFile
import com.kotlin.game.engine.scene.SceneFile
import com.kotlin.game.engine.scene.SceneSettings
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ProjectAudioTest {
    @TempDir
    lateinit var folder: Path

    private companion object {
        const val WAV_HEADER_BYTES = 44
    }

    private fun wav(name: String) = folder.resolve(name).also(SampleSounds::hum)

    private fun scene(
        music: String?,
        sound: String?,
    ) = SceneFile(
        objects =
            listOf(
                ObjectFile(
                    id = UUID.randomUUID().toString(),
                    name = "Speaker",
                    components = listOf(ComponentFile(type = ComponentTypes.SOUND_SOURCE, sound = sound, volume = 0.5f)),
                ),
            ),
        settings = SceneSettings(music = music),
    )

    @Test
    fun `import checks the file and leaves nothing behind when it is not a sound`() {
        val project = ProjectFiles.create(folder.resolve("project"))
        val ogg = folder.resolve("tone.ogg")
        javaClass.getResourceAsStream("/tone.ogg")!!.use { Files.copy(it, ogg) }
        assertEquals(ProjectFiles.AUDIO, project.importAudio(ogg).type)
        assertFailsWith<IllegalArgumentException> { project.importAudio(Files.writeString(folder.resolve("bad.wav"), "no")) }
        assertEquals(1, project.assets.size)
    }

    @Test
    fun `a WAV is measured by its samples, not by its header`() {
        val complete = wav("complete.wav")
        val bytes = Files.readAllBytes(complete)
        val seconds = AudioFiles.inspect(complete).seconds
        val half = Files.write(folder.resolve("half.wav"), bytes.copyOf(WAV_HEADER_BYTES + (bytes.size - WAV_HEADER_BYTES) / 2))
        assertEquals(seconds / 2, AudioFiles.inspect(half).seconds, 0.01f)
        val empty = Files.write(folder.resolve("empty.wav"), bytes.copyOf(WAV_HEADER_BYTES))
        assertFailsWith<IllegalArgumentException> { AudioFiles.inspect(empty) }
    }

    @Test
    fun `export copies music and source sounds and leaves unused sounds`() {
        val project = ProjectFiles.create(folder.resolve("project"))
        val music = project.importAudio(wav("music.wav"))
        val effect = project.importAudio(wav("effect.wav"))
        project.importAudio(wav("unused.wav"))
        val file = scene(project.reference(music), project.reference(effect))
        SceneFiles.write(project.startupScene, file)
        assertEquals(file, SceneFiles.read(project.startupScene))

        val exported = ProjectFiles.open(ProjectExports.export(project, folder.resolve("export")))
        assertEquals(setOf("music.wav", "effect.wav"), exported.assets.map { it.name }.toSet())
        exported.assets.forEach { assertTrue(Files.isRegularFile(exported.resolve(it.path))) }
    }

    @Test
    fun `validation reports a damaged sound and a reference to something else`() {
        val project = ProjectFiles.create(folder.resolve("project"))
        val music = project.importAudio(wav("music.wav"))
        val picture = Files.write(folder.resolve("picture.png"), byteArrayOf(1))
        val texture = project.importTexture(picture)
        SceneFiles.write(project.startupScene, scene(project.reference(music), project.reference(texture)))
        Files.writeString(project.resolve(music.path), "damaged")
        val issues = ProjectExports.validate(project)
        assertTrue(issues.any { "music.wav" in it }, issues.toString())
        assertTrue(issues.any { "not audio" in it }, issues.toString())
    }
}
