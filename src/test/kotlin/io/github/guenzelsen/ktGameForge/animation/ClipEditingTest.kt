package io.github.guenzelsen.ktGameForge.animation

import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.ComponentTypes
import io.github.guenzelsen.ktGameForge.scene.ObjectFile
import io.github.guenzelsen.ktGameForge.scene.SceneFile
import org.joml.Vector3f
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class ClipEditingTest {
    private val empty = AnimationClip("c", 1f)

    private fun key(
        clip: AnimationClip,
        time: Float,
        x: Float,
    ) = ClipEditing.record(clip, "", time, Vector3f(x, 0f, 0f), Vector3f(), Vector3f(1f, 1f, 1f))

    @Test fun `recording keys sorts them replaces equal times and extends the duration`() {
        var clip = key(empty, 2f, 4f)
        clip = key(clip, 0.5f, 1f)
        clip = key(clip, 2f, 6f)
        val track = clip.tracks.single()
        assertEquals(listOf(0.5f, 2f), track.position.map { it.time })
        assertEquals(6f, track.position.last().value[0])
        assertEquals(2f, clip.duration)
        assertEquals(listOf(0.5f, 2f), ClipEditing.keyTimes(clip, ""))
    }

    @Test fun `deleting the last key removes the track and recorded clips sample back`() {
        var clip = key(key(empty, 0f, 0f), 1f, 2f)
        assertEquals(1f, ClipSampler.sample(clip.tracks.single(), 0.5f).position!!.x, 1e-5f)
        clip = ClipEditing.delete(ClipEditing.delete(clip, "", 0f), "", 1f)
        assertTrue(clip.tracks.isEmpty())
    }

    @Test fun `interpolation change applies to the key and replacing a key keeps it`() {
        var clip = ClipEditing.interpolate(key(key(empty, 0f, 0f), 1f, 2f), "", 0f, Interpolation.STEP)
        clip = key(clip, 0f, 3f)
        assertEquals(
            Interpolation.STEP,
            clip.tracks
                .single()
                .position
                .first()
                .interpolation,
        )
    }

    @Test fun `recorded clips survive the scene file round trip and invalid ones are rejected`() {
        val clip = key(key(empty, 0f, 0f), 1f, 2f).copy(events = listOf(ClipEvent(0.5f, "mark")))
        val animator =
            ComponentFile(
                type = ComponentTypes.ANIMATOR,
                clips = listOf(clip),
                clip = "c",
                loopMode = LoopMode.PING_PONG,
                speed = 2f,
                autoPlay = false,
            )
        val file =
            SceneFile(
                objects =
                    listOf(
                        ObjectFile(
                            id =
                                Uuid
                                    .random()
                                    .toString(),
                            name = "A",
                            components = listOf(animator),
                        ),
                    ),
            )
        val back =
            SceneFiles
                .decode(SceneFiles.encode(file))
                .objects
                .single()
                .components
                .single()
        assertEquals(animator, back)
        val broken = animator.copy(clips = listOf(clip.copy(duration = 0f)))
        assertFailsWith<IllegalArgumentException> {
            SceneFiles.validate(file.copy(objects = listOf(file.objects.single().copy(components = listOf(broken)))))
        }
    }
}
