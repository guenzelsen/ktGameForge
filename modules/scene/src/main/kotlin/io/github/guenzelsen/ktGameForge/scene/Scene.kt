package io.github.guenzelsen.ktGameForge.scene

import io.github.guenzelsen.ktGameForge.input.api.ActionInput
import io.github.guenzelsen.ktGameForge.kernel.EventBus
import io.github.guenzelsen.ktGameForge.kernel.ServiceRegistry

/**
 * Owns the scene objects and the channels systems use to reach each other. It holds no simulation logic: systems
 * such as physics and the component lifecycle advance it through the scheduler.
 */
class Scene {
    val prefabDiagnostics = mutableListOf<String>()
    val gameObjects = ArrayList<GameObject>()

    /** Asset paths of the six skybox faces; resolved to a GPU resource only when a [SceneRenderView] is built. */
    var skyboxRefs: List<String>? = null
    var settings = SceneSettings()

    /** Carries events between systems, such as overlaps and sound requests. */
    val events = EventBus()

    /** Lets systems find each other through interfaces, for example the player body. */
    val services = ServiceRegistry()

    /** The state of the game's own input actions; nothing is down when the simulation runs without a player. */
    val actions: ActionInput get() = services.find<ActionInput>() ?: ActionInput.IDLE

    /** Timing and counters of the latest simulation step. */
    val stats = SimulationStats()

    private val cleanupListeners = mutableListOf<() -> Unit>()

    /** Runs [listener] whenever the scene is cleaned up, so systems can drop their runtime state. */
    fun onCleanup(listener: () -> Unit) {
        cleanupListeners.add(listener)
    }

    /** Returns all scene objects, including descendants. */
    fun objects(): List<GameObject> =
        buildList {
            fun visit(obj: GameObject) {
                add(obj)
                obj.children.forEach(::visit)
            }
            gameObjects.forEach(::visit)
        }

    /** Finds an object by its serialized identifier. */
    fun find(id: String?) = objects().firstOrNull { it.id.toString() == id }

    /** Adds a root object to the scene. */
    fun add(gameObject: GameObject) {
        gameObjects.add(gameObject)
    }

    /** Lets every system release the runtime state it keeps for this scene. */
    fun cleanup() {
        cleanupListeners.forEach { it() }
    }
}
