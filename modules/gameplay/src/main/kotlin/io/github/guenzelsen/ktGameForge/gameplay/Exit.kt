package io.github.guenzelsen.ktGameForge.gameplay

import io.github.guenzelsen.ktGameForge.audio.api.SoundRequest
import io.github.guenzelsen.ktGameForge.audio.api.SoundRequested
import io.github.guenzelsen.ktGameForge.physics.api.PlayerBody
import io.github.guenzelsen.ktGameForge.scene.Behavior
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.Scene

/** Completes the scene when the player reaches it. */
class Exit(
    config: ComponentFile,
) : Behavior(config) {
    private companion object {
        const val DEFAULT_SOUND = "audio/success.wav"
    }

    override fun onUpdate(
        owner: GameObject,
        scene: Scene,
        dt: Float,
    ) {
        val puzzle = scene.services.require<PuzzleSystem>()
        if (!puzzle.completed &&
            puzzle.canComplete() &&
            owner.colliderBounds()?.intersects(scene.services.require<PlayerBody>().bounds()) == true
        ) {
            puzzle.complete()
            scene.events.publish(SoundRequested(SoundRequest(config.sound ?: DEFAULT_SOUND)))
        }
    }
}
