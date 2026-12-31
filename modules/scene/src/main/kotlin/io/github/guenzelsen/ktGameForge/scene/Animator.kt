package io.github.guenzelsen.ktGameForge.scene

import io.github.guenzelsen.ktGameForge.animation.AnimationClip
import io.github.guenzelsen.ktGameForge.animation.ClipSampler
import io.github.guenzelsen.ktGameForge.animation.LoopMode

/**
 * Plays one of its clips on the owner's subtree. [AnimationSystem] advances it on the fixed step before physics, so
 * kinematic movers and their carried bodies stay in sync. Playback state is runtime-only and never saved; only
 * [ComponentFile.clips] and the playback settings are.
 */
class Animator(
    config: ComponentFile,
) : Component(config) {
    /** Playback position in seconds, unwrapped for [LoopMode.LOOP]. */
    var time = 0f
        private set

    /** +1 plays forward, -1 backward. */
    var direction = 1f

    var playing = config.autoPlay && config.clips.isNotEmpty()
        private set

    private var started = false
    private var posePending = false
    private var activeName =
        config.clip.ifEmpty {
            config.clips
                .firstOrNull()
                ?.name
                .orEmpty()
        }

    /** The clip being played, or null when the animator has none. */
    val activeClip: AnimationClip? get() = config.clips.firstOrNull { it.name == activeName }

    /** Returns whether a clip called [name] exists. */
    fun hasClip(name: String) = config.clips.any { it.name == name }

    /** Starts [name] from [startTime]. Unknown names are ignored. */
    fun play(
        name: String,
        startTime: Float = 0f,
    ) {
        if (!hasClip(name)) return
        activeName = name
        time = startTime
        playing = true
        posePending = true
    }

    /** Plays the active clip forward or backward from the current time, stopping at the end for [LoopMode.ONCE]. */
    fun drive(forward: Boolean) {
        direction = if (forward) 1f else -1f
        playing = true
    }

    /** Stops advancing without changing the pose. */
    fun stop() {
        playing = false
    }

    /** Jumps to [seconds] without firing events; the pose is written on the next tick. */
    fun seek(seconds: Float) {
        time = seconds
        posePending = true
    }

    /** Advances by [dt] and writes the pose to [owner]'s subtree. */
    fun tick(
        owner: GameObject,
        scene: Scene,
        dt: Float,
    ) {
        val clip = activeClip ?: return
        val first = !started
        started = true
        val advancing = playing
        if (advancing) {
            val before = time
            val delta = dt * config.speed * direction
            var next = time + delta
            if (config.loopMode == LoopMode.ONCE) {
                next = next.coerceIn(0f, clip.duration)
                if (next == clip.duration && delta > 0f || next == 0f && delta < 0f) playing = false
            }
            time = next
            fireEvents(owner, scene, clip, before, next)
        }
        if (advancing || posePending || first && config.autoPlay) apply(owner, clip, ClipSampler.wrap(time, clip.duration, config.loopMode))
        posePending = false
    }

    private fun fireEvents(
        owner: GameObject,
        scene: Scene,
        clip: AnimationClip,
        from: Float,
        to: Float,
    ) {
        if (clip.events.isEmpty() || from == to) return
        val lo = minOf(from, to)
        val hi = maxOf(from, to)
        val mode = config.loopMode
        val period = if (mode == LoopMode.PING_PONG) 2f * clip.duration else clip.duration
        clip.events.forEach { event ->
            // A ping-pong clip passes each marker twice per cycle: once going out and once coming back.
            val offsets = if (mode == LoopMode.PING_PONG) listOf(event.time, period - event.time) else listOf(event.time)
            val fired =
                offsets.any { offset ->
                    if (mode == LoopMode.ONCE) {
                        offset > lo && offset <= hi
                    } else {
                        // Smallest occurrence strictly after lo: offset + k * period.
                        val k = kotlin.math.floor((lo - offset) / period) + 1f
                        offset + k * period <= hi
                    }
                }
            if (fired) scene.events.publish(AnimationEvent(owner, clip.name, event.name))
        }
    }

    /** Writes the clip's pose at [seconds] (already wrapped) to the subtree below [owner]. */
    fun apply(
        owner: GameObject,
        clip: AnimationClip,
        seconds: Float,
    ) {
        clip.tracks.forEach { track ->
            val target = resolve(owner, track.target) ?: return@forEach
            val pose = ClipSampler.sample(track, seconds)
            pose.position?.let { target.transform.position.set(it) }
            pose.rotation?.let { target.transform.rotation.set(it) }
            pose.scale?.let { target.transform.scale.set(it) }
        }
    }

    companion object {
        /** Finds the object reached from [owner] by the name chain [path]; null when a name is missing. */
        fun resolve(
            owner: GameObject,
            path: String,
        ): GameObject? =
            if (path.isEmpty()) {
                owner
            } else {
                path.split('/').fold<String, GameObject?>(owner) { node, name ->
                    node?.children?.firstOrNull {
                        it.name ==
                            name
                    }
                }
            }
    }
}
