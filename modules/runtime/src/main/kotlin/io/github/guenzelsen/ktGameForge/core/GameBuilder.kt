package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.gameplay.GameplayModule
import io.github.guenzelsen.ktGameForge.kernel.EngineSystem
import io.github.guenzelsen.ktGameForge.scene.Behavior
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.GameModule
import io.github.guenzelsen.ktGameForge.scene.Scene

/** Collects what a game adds to the engine; the receiver of the block passed to [KtGameForge.run]. */
class GameBuilder {
    private val behaviors = LinkedHashMap<String, (ComponentFile) -> Behavior>()
    private val systems = mutableListOf<(Scene) -> EngineSystem>()

    /** Adds a behavior that scene files and the editor know as [name]. The name must not be taken yet. */
    fun behavior(
        name: String,
        factory: (ComponentFile) -> Behavior,
    ) {
        require(name.isNotBlank()) { "A behavior needs a name" }
        require(name !in behaviors && name !in GameplayModule.behaviors) { "Behavior '$name' already exists" }
        behaviors[name] = factory
    }

    /** Adds a simulation system, created once for the running scene and run after the built-in systems. */
    fun system(factory: (Scene) -> EngineSystem) {
        systems.add(factory)
    }

    /** The behaviors and systems added so far. */
    fun build(): GameModule {
        val addedBehaviors = behaviors.toMap()
        val addedSystems = systems.toList()
        return object : GameModule {
            override val behaviors = addedBehaviors

            override fun systems(scene: Scene) = addedSystems.map { it(scene) }
        }
    }
}
