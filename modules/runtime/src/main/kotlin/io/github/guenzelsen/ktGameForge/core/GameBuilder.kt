package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.gameplay.GameplayModule
import io.github.guenzelsen.ktGameForge.kernel.EngineSystem
import io.github.guenzelsen.ktGameForge.scene.Behavior
import io.github.guenzelsen.ktGameForge.scene.BehaviorSetting
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.GameModule
import io.github.guenzelsen.ktGameForge.scene.Scene

/** Collects what a game adds to the engine; the receiver of the block passed to [KtGameForge.run]. */
class GameBuilder {
    private val behaviors = LinkedHashMap<String, (ComponentFile) -> Behavior>()
    private val behaviorSettings = LinkedHashMap<String, List<BehaviorSetting>>()
    private val systems = mutableListOf<(Scene) -> EngineSystem>()

    /**
     * Adds a behavior that scene files and the editor know as [name]. The name must not be taken yet. Each of
     * [settings] is edited per object in the Inspector and read back through the accessors of [Behavior].
     */
    fun behavior(
        name: String,
        factory: (ComponentFile) -> Behavior,
        vararg settings: BehaviorSetting,
    ) {
        require(name.isNotBlank()) { "A behavior needs a name" }
        require(name !in behaviors && name !in GameplayModule.behaviors) { "Behavior '$name' already exists" }
        require(settings.map { it.name }.distinct().size == settings.size) { "Behavior '$name' declares a setting twice" }
        behaviors[name] = factory
        behaviorSettings[name] = settings.toList()
    }

    /** Adds a simulation system, created once for the running scene and run after the built-in systems. */
    fun system(factory: (Scene) -> EngineSystem) {
        systems.add(factory)
    }

    /** The behaviors and systems added so far. */
    fun build(): GameModule {
        val addedBehaviors = behaviors.toMap()
        val addedSettings = behaviorSettings.toMap()
        val addedSystems = systems.toList()
        return object : GameModule {
            override val behaviors = addedBehaviors

            override val behaviorSettings = addedSettings

            override fun systems(scene: Scene) = addedSystems.map { it(scene) }
        }
    }
}
