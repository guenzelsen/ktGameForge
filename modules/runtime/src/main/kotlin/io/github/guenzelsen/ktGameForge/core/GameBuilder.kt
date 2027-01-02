package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.gameplay.GameplayModule
import io.github.guenzelsen.ktGameForge.input.api.InputActionDeclaration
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
    private val systems = mutableListOf<(Scene) -> List<EngineSystem>>()
    private val inputActions = LinkedHashMap<Enum<*>, InputActionDeclaration>()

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
        systems.add { scene -> listOf(factory(scene)) }
    }

    /** Adds an input action that game code reads as [action] through [Scene.actions] and the player can rebind. */
    fun inputAction(
        action: Enum<*>,
        declaration: InputActionDeclaration,
    ) {
        require(action !in inputActions) { "Input action '${action.name}' already exists" }
        require(inputActions.values.none { it.id == declaration.id }) { "Input action ID '${declaration.id}' already exists" }
        inputActions[action] = declaration
    }

    /** Adds everything in [module], under the same rules as adding it piece by piece. */
    fun include(module: GameModule) {
        module.behaviors.forEach { (name, factory) ->
            behavior(name, factory, *module.behaviorSettings[name].orEmpty().toTypedArray())
        }
        module.inputActions.forEach(::inputAction)
        systems.add(module::systems)
    }

    /** Everything added so far. */
    fun build(): GameModule {
        val addedBehaviors = behaviors.toMap()
        val addedSettings = behaviorSettings.toMap()
        val addedSystems = systems.toList()
        val addedInputActions = inputActions.toMap()
        return object : GameModule {
            override val behaviors = addedBehaviors

            override val behaviorSettings = addedSettings

            override val inputActions = addedInputActions

            override fun systems(scene: Scene) = addedSystems.flatMap { it(scene) }
        }
    }
}
