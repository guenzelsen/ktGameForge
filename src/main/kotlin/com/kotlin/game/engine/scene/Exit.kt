package com.kotlin.game.engine.scene

/** Completes the scene when the player reaches it. */
class Exit(config: ComponentFile) : KotlinBehavior(config) {
    private companion object {
        const val SUCCESS_SOUND = "audio/success.wav"
    }

    override fun onUpdate(owner: GameObject, scene: Scene, dt: Float) {
        if (!scene.completed && scene.plateActive && owner.colliderBounds()?.intersects(scene.playerBounds()) == true) {
            scene.completed = true
            scene.playSound(SUCCESS_SOUND)
        }
    }
}
