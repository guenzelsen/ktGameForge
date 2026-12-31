package io.github.guenzelsen.ktGameForge.animation

import org.joml.Vector3f
import kotlin.math.abs

/** Pure edit operations behind the keyframe editor. Each returns a new clip; recorded keys use the shared clip format. */
object ClipEditing {
    /** Two key times closer than this are the same key. */
    const val KEY_EPSILON = 1e-3f

    /**
     * Records the transform of the object reached by [target] at [time]. A key already at that time is replaced, and the
     * clip grows to include [time].
     */
    fun record(
        clip: AnimationClip,
        target: String,
        time: Float,
        position: Vector3f,
        rotation: Vector3f,
        scale: Vector3f,
    ): AnimationClip {
        require(time.isFinite() && time >= 0f) { "Key time must be non-negative" }
        val existing = clip.tracks.firstOrNull { it.target == target } ?: Track(target)
        val updated =
            existing.copy(
                position = upsert(existing.position, Keyframe(time, listOf(position.x, position.y, position.z))),
                rotation = upsert(existing.rotation, Keyframe(time, ClipSampler.quaternionOf(rotation))),
                scale = upsert(existing.scale, Keyframe(time, listOf(scale.x, scale.y, scale.z))),
            )
        val tracks =
            if (clip.tracks.any { it.target == target }) {
                clip.tracks.map {
                    if (it.target ==
                        target
                    ) {
                        updated
                    } else {
                        it
                    }
                }
            } else {
                clip.tracks + updated
            }
        return clip.copy(tracks = tracks, duration = maxOf(clip.duration, time))
    }

    /** Removes the keys at [time] from [target]'s track; an empty track disappears. */
    fun delete(
        clip: AnimationClip,
        target: String,
        time: Float,
    ): AnimationClip {
        val tracks =
            clip.tracks.mapNotNull { track ->
                if (track.target != target) return@mapNotNull track
                val trimmed =
                    track.copy(
                        position = track.position.filterNot { same(it.time, time) },
                        rotation = track.rotation.filterNot { same(it.time, time) },
                        scale = track.scale.filterNot { same(it.time, time) },
                    )
                trimmed.takeIf { it.position.isNotEmpty() || it.rotation.isNotEmpty() || it.scale.isNotEmpty() }
            }
        return clip.copy(tracks = tracks)
    }

    /** Sorted distinct key times of [target]'s track. */
    fun keyTimes(
        clip: AnimationClip,
        target: String,
    ): List<Float> {
        val track = clip.tracks.firstOrNull { it.target == target } ?: return emptyList()
        return (track.position + track.rotation + track.scale).map { it.time }.sorted().fold(mutableListOf<Float>()) { times, t ->
            if (times.isEmpty() || !same(times.last(), t)) times.add(t)
            times
        }
    }

    /** Switches every key of [target]'s track at [time] to [interpolation]. */
    fun interpolate(
        clip: AnimationClip,
        target: String,
        time: Float,
        interpolation: Interpolation,
    ): AnimationClip {
        fun set(keys: List<Keyframe>) = keys.map { if (same(it.time, time)) it.copy(interpolation = interpolation) else it }
        return clip.copy(
            tracks =
                clip.tracks.map {
                    if (it.target ==
                        target
                    ) {
                        it.copy(position = set(it.position), rotation = set(it.rotation), scale = set(it.scale))
                    } else {
                        it
                    }
                },
        )
    }

    /** Time of the last key or event, the shortest duration that still contains everything in [clip]. */
    fun lastTime(clip: AnimationClip): Float = (clip.tracks.flatMap { it.position + it.rotation + it.scale }.map { it.time } + clip.events.map { it.time }).maxOrNull() ?: 0f

    private fun upsert(
        keys: List<Keyframe>,
        key: Keyframe,
    ): List<Keyframe> {
        val old = keys.firstOrNull { same(it.time, key.time) }
        return (
            keys.filterNot {
                same(
                    it.time,
                    key.time,
                )
            } + key.copy(interpolation = old?.interpolation ?: key.interpolation)
        ).sortedBy { it.time }
    }

    private fun same(
        a: Float,
        b: Float,
    ) = abs(a - b) < KEY_EPSILON
}
