package io.github.guenzelsen.ktGameForge.animation

import org.joml.Vector3f
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ClipSamplerTest {
    private val identity = listOf(0f, 0f, 0f, 1f)

    private fun moveX(
        vararg keys: Pair<Float, Float>,
        interpolation: Interpolation = Interpolation.LINEAR,
    ) = Track(position = keys.map { (t, x) -> Keyframe(t, listOf(x, 0f, 0f), interpolation) })

    @Test fun `linear interpolation blends between keys and clamps outside them`() {
        val track = moveX(0f to 0f, 2f to 4f)
        assertEquals(1f, ClipSampler.sample(track, 0.5f).position!!.x, 1e-5f)
        assertEquals(0f, ClipSampler.sample(track, -1f).position!!.x)
        assertEquals(4f, ClipSampler.sample(track, 9f).position!!.x)
    }

    @Test fun `step interpolation holds the previous value`() {
        val track = moveX(0f to 0f, 1f to 5f, 2f to 9f, interpolation = Interpolation.STEP)
        assertEquals(0f, ClipSampler.sample(track, 0.99f).position!!.x)
        assertEquals(5f, ClipSampler.sample(track, 1.5f).position!!.x)
    }

    @Test fun `empty channels are not animated`() {
        val pose = ClipSampler.sample(moveX(0f to 1f), 0f)
        assertNotNull(pose.position)
        assertNull(pose.rotation)
        assertNull(pose.scale)
    }

    @Test fun `rotation keys round trip through euler degrees`() {
        val euler = Vector3f(30f, -45f, 60f)
        val track = Track(rotation = listOf(Keyframe(0f, ClipSampler.quaternionOf(euler))))
        val sampled = ClipSampler.sample(track, 0f).rotation!!
        assertEquals(euler.x, sampled.x, 1e-3f)
        assertEquals(euler.y, sampled.y, 1e-3f)
        assertEquals(euler.z, sampled.z, 1e-3f)
    }

    @Test fun `rotation slerps halfway`() {
        val quarter = ClipSampler.quaternionOf(Vector3f(0f, 90f, 0f))
        val track = Track(rotation = listOf(Keyframe(0f, identity), Keyframe(1f, quarter)))
        assertEquals(45f, ClipSampler.sample(track, 0.5f).rotation!!.y, 1e-3f)
    }

    @Test fun `wrap handles once loop and ping pong`() {
        assertEquals(2f, ClipSampler.wrap(5f, 2f, LoopMode.ONCE))
        assertEquals(1f, ClipSampler.wrap(5f, 2f, LoopMode.LOOP), 1e-5f)
        assertEquals(1f, ClipSampler.wrap(3f, 2f, LoopMode.PING_PONG), 1e-5f)
        assertEquals(0.5f, ClipSampler.wrap(-0.5f, 2f, LoopMode.PING_PONG), 1e-5f)
    }

    @Test fun `events between two times are ordered and exclusive of the start`() {
        val clip = AnimationClip(duration = 3f, events = listOf(ClipEvent(2f, "b"), ClipEvent(1f, "a"), ClipEvent(3f, "c")))
        assertEquals(listOf("a", "b"), ClipSampler.eventsBetween(clip, 0f, 2f).map { it.name })
        assertEquals(listOf("c"), ClipSampler.eventsBetween(clip, 2f, 3f).map { it.name })
    }
}
