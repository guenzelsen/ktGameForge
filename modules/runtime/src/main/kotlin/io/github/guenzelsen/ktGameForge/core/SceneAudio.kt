package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.audio.api.AudioOutput
import io.github.guenzelsen.ktGameForge.audio.api.PlayResult
import io.github.guenzelsen.ktGameForge.audio.api.SoundHandle
import io.github.guenzelsen.ktGameForge.audio.api.SoundRequest
import io.github.guenzelsen.ktGameForge.math.Camera
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.Scene
import io.github.guenzelsen.ktGameForge.scene.SoundSource
import org.joml.Vector3f

/**
 * Keeps what is heard in step with the scene, once per frame: the listener follows the camera, the level's music plays
 * whenever the scene is not being edited, and sound sources play while the world runs, loops only within their range.
 * Stopping effects never ends the music.
 */
class SceneAudio(
    private val scene: Scene,
    private val audio: AudioOutput,
) {
    /** A source that was asked to play. A failed [result] is kept until the world stops, so it is not retried every frame. */
    private class Emitter(
        val request: SoundRequest,
        val result: PlayResult,
    ) {
        val handle: SoundHandle? get() = (result as? PlayResult.Started)?.handle
    }

    private val emitters = HashMap<SoundSource, Emitter>()
    private var wasRunning = false

    /**
     * @param editing the scene is being edited: nothing from it plays. Sounds previewed there are left alone.
     * @param running the world advances. Sources are silent otherwise.
     * @param ringOut lets effects already playing finish after the world stops, as on a level-complete screen.
     */
    fun update(
        editing: Boolean,
        running: Boolean,
        camera: Camera,
        ringOut: Boolean = false,
    ) {
        val forward = camera.getForward()
        val up = camera.getRight().cross(forward, Vector3f())
        audio.setListener(camera.position, forward, up)
        audio.playMusic(if (editing) null else scene.settings.music)
        if (running) {
            updateSources(camera.position)
        } else if (wasRunning) {
            emitters.values.forEach { it.handle?.stop() }
            // Stopping effects clears their errors, so what failed is tried and reported again on resume.
            emitters.values.removeIf { it.result is PlayResult.Failed }
            if (!ringOut) audio.stopEffects()
        }
        if (editing) emitters.clear()
        wasRunning = running
    }

    private fun updateSources(listener: Vector3f) {
        val live = HashMap<SoundSource, GameObject>()
        scene.objects().forEach { obj -> obj.component<SoundSource>()?.let { live[it] = obj } }
        emitters.keys.filter { it !in live }.forEach { emitters.remove(it)?.handle?.stop() }
        live.forEach { (source, owner) -> updateSource(source, owner.transform.getWorldMatrix().getTranslation(Vector3f()), listener) }
    }

    private fun updateSource(
        source: SoundSource,
        position: Vector3f,
        listener: Vector3f,
    ) {
        val config = source.config
        val sound = config.sound
        val request = sound?.let { SoundRequest(it, volume = config.volume, range = config.range, loop = config.loop) }
        var current = emitters[source]
        if (current != null && current.request != request) {
            current.handle?.stop()
            emitters.remove(source)
            current = null
        }
        if (request == null) return
        val handle = current?.handle
        // Only loops within earshot hold one of the device's few voices. The margin keeps one at the edge from flickering.
        val reach = if (handle == null) request.range else request.range * RELEASE_MARGIN
        val audible = !request.loop || position.distance(listener) <= reach
        if (handle != null && !audible) {
            handle.stop()
            emitters.remove(source)
            return
        }
        // Every source waits for a free voice; only a loop starts again after a pause silenced it.
        val waiting = current?.result == PlayResult.Busy || (request.loop && handle?.playing == false)
        if (audible && (current == null || waiting)) {
            handle?.stop()
            emitters[source] = Emitter(request, audio.play(request.copy(position = position)))
        } else {
            handle?.moveTo(position)
        }
    }

    private companion object {
        /** A loop is stopped this many times its range away, where it has long been silent. */
        const val RELEASE_MARGIN = 1.1f
    }
}
