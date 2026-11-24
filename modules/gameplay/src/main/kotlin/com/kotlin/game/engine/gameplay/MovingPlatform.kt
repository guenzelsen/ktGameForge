package com.kotlin.game.engine.gameplay

import com.kotlin.game.engine.animation.AnimationClip
import com.kotlin.game.engine.animation.ClipNames
import com.kotlin.game.engine.animation.Keyframe
import com.kotlin.game.engine.animation.LoopMode
import com.kotlin.game.engine.animation.Track
import com.kotlin.game.engine.scene.AnimationSystem
import com.kotlin.game.engine.scene.Animator
import com.kotlin.game.engine.scene.ComponentFile
import com.kotlin.game.engine.scene.ComponentTypes
import com.kotlin.game.engine.scene.GameObject
import com.kotlin.game.engine.scene.KotlinBehavior
import com.kotlin.game.engine.scene.Scene

/**
 * Slides its owner back and forth along local X between its start and start + [ComponentFile.travel] with a
 * ping-pong clip played by an [Animator]. An [Animator] on the same object with a clip named [MOVE_CLIP] replaces the
 * synthesized motion. Pair it with a kinematic rigid body so the physics pass carries and pushes dynamic bodies.
 */
class MovingPlatform(
    config: ComponentFile,
) : KotlinBehavior(config) {
    private companion object {
        const val MOVE_CLIP = ClipNames.MOVE
        const val SPEED = 1.5f
    }

    private var attachedAnimator: Animator? = null

    override fun onCreate(
        owner: GameObject,
        scene: Scene,
    ) {
        val authored = owner.component<Animator>()?.takeIf { it.hasClip(MOVE_CLIP) }
        if (authored != null) {
            authored.play(MOVE_CLIP)
            return
        }
        if (config.travel <= 0f) return
        val start = owner.transform.position
        val duration = config.travel / SPEED
        val clip =
            AnimationClip(
                MOVE_CLIP,
                duration,
                listOf(
                    Track(
                        position =
                            listOf(
                                Keyframe(0f, listOf(start.x, start.y, start.z)),
                                Keyframe(duration, listOf(start.x + config.travel, start.y, start.z)),
                            ),
                    ),
                ),
            )
        val file = ComponentFile(type = ComponentTypes.ANIMATOR, clips = listOf(clip), clip = MOVE_CLIP, loopMode = LoopMode.PING_PONG)
        attachedAnimator = Animator(file).also { scene.services.find<AnimationSystem>()?.attach(owner, it) }
    }

    override fun onDestroy(
        owner: GameObject,
        scene: Scene,
    ) {
        attachedAnimator?.let { scene.services.find<AnimationSystem>()?.detach(it) }
        attachedAnimator = null
    }
}
