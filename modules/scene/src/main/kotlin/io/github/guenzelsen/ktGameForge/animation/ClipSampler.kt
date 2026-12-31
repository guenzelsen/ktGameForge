package io.github.guenzelsen.ktGameForge.animation

import org.joml.Quaternionf
import org.joml.Vector3f

/** Evaluates clips at a time. Pure and independent of scenes and rendering. */
object ClipSampler {
    private const val VECTOR_SIZE = 3
    private const val QUATERNION_SIZE = 4

    /** Maps unbounded playback [time] into the clip according to [mode]. */
    fun wrap(
        time: Float,
        duration: Float,
        mode: LoopMode,
    ): Float {
        if (duration <= 0f) return 0f
        return when (mode) {
            LoopMode.ONCE -> time.coerceIn(0f, duration)
            LoopMode.LOOP -> modulo(time, duration)
            LoopMode.PING_PONG -> {
                val phase = modulo(time, 2f * duration)
                if (phase > duration) 2f * duration - phase else phase
            }
        }
    }

    private fun modulo(
        value: Float,
        period: Float,
    ): Float = (value % period).let { if (it < 0f) it + period else it }

    /** Samples [track] at [time] seconds. */
    fun sample(
        track: Track,
        time: Float,
    ): Pose =
        Pose(
            vector(track.position, time),
            rotation(track.rotation, time),
            vector(track.scale, time),
        )

    /** Returns the keyframe pair around [time] and the blend factor, or null when [keys] is empty. */
    private fun bracket(
        keys: List<Keyframe>,
        time: Float,
    ): Triple<Keyframe, Keyframe, Float>? {
        if (keys.isEmpty()) return null
        if (time <= keys.first().time) return Triple(keys.first(), keys.first(), 0f)
        if (time >= keys.last().time) return Triple(keys.last(), keys.last(), 0f)
        val next = keys.indexOfFirst { it.time > time }
        val a = keys[next - 1]
        val b = keys[next]
        val factor = if (a.interpolation == Interpolation.STEP) 0f else (time - a.time) / (b.time - a.time)
        return Triple(a, b, factor)
    }

    private fun vector(
        keys: List<Keyframe>,
        time: Float,
    ): Vector3f? {
        val (a, b, factor) = bracket(keys, time) ?: return null
        require(a.value.size == VECTOR_SIZE && b.value.size == VECTOR_SIZE) { "Vector keys need three values" }
        return Vector3f(a.value[0], a.value[1], a.value[2]).lerp(Vector3f(b.value[0], b.value[1], b.value[2]), factor)
    }

    private fun rotation(
        keys: List<Keyframe>,
        time: Float,
    ): Vector3f? {
        val (a, b, factor) = bracket(keys, time) ?: return null
        val euler = quaternion(a).slerp(quaternion(b), factor).normalize().getEulerAnglesXYZ(Vector3f())
        return euler.set(
            Math.toDegrees(euler.x.toDouble()).toFloat(),
            Math.toDegrees(euler.y.toDouble()).toFloat(),
            Math.toDegrees(euler.z.toDouble()).toFloat(),
        )
    }

    private fun quaternion(key: Keyframe): Quaternionf {
        require(key.value.size == QUATERNION_SIZE) { "Rotation keys need four values" }
        return Quaternionf(key.value[0], key.value[1], key.value[2], key.value[3]).normalize()
    }

    /** Converts Euler XYZ degrees, as stored on a transform, to the quaternion form used by rotation keys. */
    fun quaternionOf(degrees: Vector3f): List<Float> {
        val q =
            Quaternionf().rotationXYZ(
                Math.toRadians(degrees.x.toDouble()).toFloat(),
                Math.toRadians(degrees.y.toDouble()).toFloat(),
                Math.toRadians(degrees.z.toDouble()).toFloat(),
            )
        return listOf(q.x, q.y, q.z, q.w)
    }

    /** Events with time in (from, to], in order; used to fire markers passed during one playback step. */
    fun eventsBetween(
        clip: AnimationClip,
        from: Float,
        to: Float,
    ): List<ClipEvent> = clip.events.filter { it.time > from && it.time <= to }.sortedBy { it.time }
}
