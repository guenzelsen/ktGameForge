package com.kotlin.game.engine.gameplay

import com.kotlin.game.engine.audio.api.SoundRequested
import com.kotlin.game.engine.scene.ComponentFile
import com.kotlin.game.engine.scene.GameObject
import com.kotlin.game.engine.scene.KotlinBehavior
import com.kotlin.game.engine.scene.Scene

/** Moves to its open height when activated. */
class Door(config: ComponentFile) : KotlinBehavior(config) {
    private companion object {
        const val MOVE_SPEED = 3f
        const val OPEN_SOUND = "audio/door.wav"
    }

    var open = false
    private var startY = 0f
    private var sounded = false
    override fun onCreate(owner: GameObject, scene: Scene) { startY = owner.transform.position.y }
    override fun onUpdate(owner: GameObject, scene: Scene, dt: Float) {
        val target = startY + if (open) config.travel else 0f
        val difference = target - owner.transform.position.y
        owner.transform.position.y += difference.coerceIn(-dt * MOVE_SPEED, dt * MOVE_SPEED)
        if (open && !sounded) scene.events.publish(SoundRequested(OPEN_SOUND))
        sounded = open
    }
}
