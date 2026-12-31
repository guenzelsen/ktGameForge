package io.github.guenzelsen.ktGameForge.scene

import io.github.guenzelsen.ktGameForge.kernel.Phase

/** Lifecycle hooks called while a component is in simulation. */
open class Component(
    var config: ComponentFile,
) {
    /** Simulation phase in which [onUpdate] runs; behaviors that must resolve before gameplay rules use [Phase.GAMEPLAY]. */
    open val updatePhase: Phase = Phase.BEHAVIOR

    /** Called when the component first joins a running scene. */
    open fun onCreate(
        owner: GameObject,
        scene: Scene,
    ) {}

    /** Called once per simulation step. */
    open fun onUpdate(
        owner: GameObject,
        scene: Scene,
        dt: Float,
    ) {}

    /** Called when the component leaves a running scene. */
    open fun onDestroy(
        owner: GameObject,
        scene: Scene,
    ) {}

    /** Called when the owner starts overlapping another object. */
    open fun onEnter(
        owner: GameObject,
        other: GameObject,
        scene: Scene,
    ) {}

    /** Called when the owner stops overlapping another object. */
    open fun onExit(
        owner: GameObject,
        other: GameObject,
        scene: Scene,
    ) {}
}
