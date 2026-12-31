package io.github.guenzelsen.ktGameForge.scene

import io.github.guenzelsen.ktGameForge.kernel.EngineSystem
import io.github.guenzelsen.ktGameForge.kernel.Phase
import io.github.guenzelsen.ktGameForge.kernel.SystemScheduler

/**
 * Starts and destroys components as they join or leave the scene, delivers overlap hooks, and runs component
 * updates in the phase each component asks for.
 */
class ComponentLifecycleSystem(
    private val scene: Scene,
) : EngineSystem {
    private val started = LinkedHashMap<Component, GameObject>()
    private var live = emptyMap<Component, GameObject>()

    override fun install(scheduler: SystemScheduler) {
        scheduler.on(Phase.LIFECYCLE, ::refresh)
        scheduler.on(Phase.GAMEPLAY) { dt -> update(Phase.GAMEPLAY, dt) }
        scheduler.on(Phase.BEHAVIOR) { dt -> update(Phase.BEHAVIOR, dt) }
        scene.events.subscribe<OverlapEvent.Began> { event ->
            event.a.components.forEach { it.onEnter(event.a, event.b, scene) }
            event.b.components.forEach { it.onEnter(event.b, event.a, scene) }
        }
        scene.events.subscribe<OverlapEvent.Ended> { event ->
            event.a.components
                .filter { it in live }
                .forEach { it.onExit(event.a, event.b, scene) }
            event.b.components
                .filter { it in live }
                .forEach { it.onExit(event.b, event.a, scene) }
        }
        scene.onCleanup(::destroyAll)
    }

    private fun refresh(
        @Suppress("UNUSED_PARAMETER") dt: Float,
    ) {
        live = scene.objects().flatMap { obj -> obj.components.map { it to obj } }.toMap()
        started.keys
            .toList()
            .filter { it !in live }
            .forEach { it.onDestroy(started.remove(it)!!, scene) }
        live.forEach { (component, owner) ->
            if (component !in started) {
                started[component] = owner
                component.onCreate(owner, scene)
            }
        }
    }

    private fun update(
        phase: Phase,
        dt: Float,
    ) {
        live.filterKeys { it.updatePhase == phase }.forEach { (component, owner) -> component.onUpdate(owner, scene, dt) }
    }

    private fun destroyAll() {
        started.forEach { (component, owner) -> component.onDestroy(owner, scene) }
        started.clear()
        live = emptyMap()
    }
}
