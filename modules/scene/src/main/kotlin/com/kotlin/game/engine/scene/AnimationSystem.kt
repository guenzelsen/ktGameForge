package com.kotlin.game.engine.scene

import com.kotlin.game.engine.kernel.EngineSystem
import com.kotlin.game.engine.kernel.Phase
import com.kotlin.game.engine.kernel.SystemScheduler

/**
 * Advances every [Animator] on the fixed step in [Phase.PRE_PHYSICS], ahead of the kinematic pass. Behaviors that
 * need motion without an authored component attach a private animator with [attach]; it is never serialized.
 */
class AnimationSystem(
    private val scene: Scene,
) : EngineSystem {
    private val attached = LinkedHashMap<Animator, GameObject>()

    override fun install(scheduler: SystemScheduler) {
        scene.services.register(this)
        scheduler.on(Phase.PRE_PHYSICS, ::step)
        scene.onCleanup { attached.clear() }
    }

    /** Runs [animator] against [owner] until [detach]. */
    fun attach(
        owner: GameObject,
        animator: Animator,
    ) {
        attached[animator] = owner
    }

    /** Stops running a previously attached animator. */
    fun detach(animator: Animator) {
        attached.remove(animator)
    }

    private fun step(dt: Float) {
        scene.objects().forEach { obj -> obj.components.filterIsInstance<Animator>().forEach { it.tick(obj, scene, dt) } }
        attached.toList().forEach { (animator, owner) -> animator.tick(owner, scene, dt) }
    }
}
