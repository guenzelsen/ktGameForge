package io.github.guenzelsen.ktGameForge.gameplay

import io.github.guenzelsen.ktGameForge.animation.AnimationClip
import io.github.guenzelsen.ktGameForge.animation.ClipNames
import io.github.guenzelsen.ktGameForge.animation.Keyframe
import io.github.guenzelsen.ktGameForge.animation.LoopMode
import io.github.guenzelsen.ktGameForge.animation.Track
import io.github.guenzelsen.ktGameForge.scene.AnimationSystem
import io.github.guenzelsen.ktGameForge.scene.Animator
import io.github.guenzelsen.ktGameForge.scene.Behavior
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.ComponentTypes
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.Scene

/**
 * Slides its owner back and forth along local X between its start and start + [ComponentFile.travel] with a
 * ping-pong clip played by an [Animator]. An [Animator] on the same object with a clip named [MOVE_CLIP] replaces the
 * synthesized motion. Pair it with a kinematic rigid body so the physics pass carries and pushes dynamic bodies.
 */
class MovingPlatform(
    config: ComponentFile,
) : Behavior(config) {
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
