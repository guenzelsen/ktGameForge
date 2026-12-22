package com.kotlin.game.engine.gameplay

import com.kotlin.game.engine.animation.AnimationClip
import com.kotlin.game.engine.animation.ClipNames
import com.kotlin.game.engine.animation.Keyframe
import com.kotlin.game.engine.animation.LoopMode
import com.kotlin.game.engine.animation.Track
import com.kotlin.game.engine.audio.api.SoundRequest
import com.kotlin.game.engine.audio.api.SoundRequested
import com.kotlin.game.engine.scene.AnimationSystem
import com.kotlin.game.engine.scene.Animator
import com.kotlin.game.engine.scene.ComponentFile
import com.kotlin.game.engine.scene.ComponentTypes
import com.kotlin.game.engine.scene.GameObject
import com.kotlin.game.engine.scene.KotlinBehavior
import com.kotlin.game.engine.scene.Scene
import org.joml.Vector3f

/**
 * Plays its open clip forward when activated and backward when released. An [Animator] on the same object with a clip
 * named [OPEN_CLIP] supplies authored motion; otherwise a clip rising by [ComponentFile.travel] is synthesized.
 */
class Door(
    config: ComponentFile,
) : KotlinBehavior(config) {
    private companion object {
        const val OPEN_CLIP = ClipNames.OPEN
        const val MOVE_SPEED = 3f
        const val DEFAULT_SOUND = "audio/door.wav"
    }

    var open = false
    private var sounded = false
    private var driven = false
    private var animator: Animator? = null
    private var attachedAnimator: Animator? = null

    override fun onCreate(
        owner: GameObject,
        scene: Scene,
    ) {
        val authored = owner.component<Animator>()?.takeIf { it.hasClip(OPEN_CLIP) }
        animator = authored?.also {
            it.play(OPEN_CLIP)
            it.stop()
        } ?: synthesize(owner, scene)
    }

    override fun onDestroy(
        owner: GameObject,
        scene: Scene,
    ) {
        attachedAnimator?.let { scene.services.find<AnimationSystem>()?.detach(it) }
        attachedAnimator = null
    }

    override fun onUpdate(
        owner: GameObject,
        scene: Scene,
        dt: Float,
    ) {
        if (open != driven) {
            driven = open
            animator?.drive(open)
        }
        if (open && !sounded) {
            val position = owner.transform.getWorldMatrix().getTranslation(Vector3f())
            scene.events.publish(SoundRequested(SoundRequest(config.sound ?: DEFAULT_SOUND, position)))
        }
        sounded = open
    }

    private fun synthesize(
        owner: GameObject,
        scene: Scene,
    ): Animator? {
        if (config.travel <= 0f) return null
        val start = owner.transform.position
        val duration = config.travel / MOVE_SPEED
        val clip =
            AnimationClip(
                OPEN_CLIP,
                duration,
                listOf(
                    Track(
                        position =
                            listOf(
                                Keyframe(0f, listOf(start.x, start.y, start.z)),
                                Keyframe(duration, listOf(start.x, start.y + config.travel, start.z)),
                            ),
                    ),
                ),
            )
        val file =
            ComponentFile(
                type = ComponentTypes.ANIMATOR,
                clips = listOf(clip),
                clip = OPEN_CLIP,
                loopMode = LoopMode.ONCE,
                autoPlay = false,
            )
        return Animator(file).also {
            attachedAnimator = it
            scene.services.find<AnimationSystem>()?.attach(owner, it)
        }
    }
}
