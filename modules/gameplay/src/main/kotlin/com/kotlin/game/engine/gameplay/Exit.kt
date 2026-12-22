package com.kotlin.game.engine.gameplay

import com.kotlin.game.engine.audio.api.SoundRequest
import com.kotlin.game.engine.audio.api.SoundRequested
import com.kotlin.game.engine.physics.api.PlayerBody
import com.kotlin.game.engine.scene.ComponentFile
import com.kotlin.game.engine.scene.GameObject
import com.kotlin.game.engine.scene.KotlinBehavior
import com.kotlin.game.engine.scene.Scene

/** Completes the scene when the player reaches it. */
class Exit(
    config: ComponentFile,
) : KotlinBehavior(config) {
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
