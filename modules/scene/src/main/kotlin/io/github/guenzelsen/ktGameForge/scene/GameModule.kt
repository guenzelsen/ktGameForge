package io.github.guenzelsen.ktGameForge.scene

import io.github.guenzelsen.ktGameForge.kernel.EngineSystem

/** What a game adds to the engine: behaviors that scene files name, and simulation systems. */
interface GameModule {
    /** Behavior factories by the name stored in scene files. */
    val behaviors: Map<String, (ComponentFile) -> Behavior> get() = emptyMap()

    /** The settings each behavior declares, by behavior name. */
    val behaviorSettings: Map<String, List<BehaviorSetting>> get() = emptyMap()

    /**
     * Creates this module's systems for [scene], in the order they run inside a phase. They stay installed when
     * the scene content is replaced, so they drop their runtime state through [Scene.onCleanup].
     */
    fun systems(scene: Scene): List<EngineSystem> = emptyList()

    /** Makes the behaviors known to scene loading and the editor. Call before loading a scene. */
    fun register() {
        behaviors.forEach { (name, factory) -> Components.register(name, factory, behaviorSettings[name].orEmpty()) }
    }
}
