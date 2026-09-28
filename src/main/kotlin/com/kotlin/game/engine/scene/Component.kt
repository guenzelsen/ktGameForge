package com.kotlin.game.engine.scene

/** Serializable component configuration. Runtime state lives in Component instances. */
data class ComponentFile(
    val type: String = "collider",
    val body: String = "static",
    val gravity: Boolean = true,
    val layer: Int = 1,
    val mask: Int = -1,
    val center: List<Float> = listOf(0f, 0f, 0f),
    val halfExtents: List<Float> = listOf(0.5f, 0.5f, 0.5f),
    val color: List<Float> = listOf(1f, 1f, 1f),
    val intensity: Float = 1f,
    val range: Float = 20f,
    val lightKind: String = "point",
    val behavior: String = "pressurePlate",
    val target: String? = null,
    val distance: Float = 4f,
    val travel: Float = 3f,
    val texture: String? = null,
    val specular: Float = 0.3f,
    val shininess: Float = 32f
)

/** Hooks run only during simulation. Removal/replacement pairs every creation with destruction. */
open class Component(var config: ComponentFile) {
    open fun onCreate(owner: GameObject, scene: Scene) {}
    open fun onUpdate(owner: GameObject, scene: Scene, dt: Float) {}
    open fun onDestroy(owner: GameObject, scene: Scene) {}
    open fun onEnter(owner: GameObject, other: GameObject, scene: Scene) {}
    open fun onExit(owner: GameObject, other: GameObject, scene: Scene) {}
}

open class KotlinBehavior(config: ComponentFile) : Component(config)
class MeshRenderer(config: ComponentFile = ComponentFile(type = "meshRenderer")) : Component(config)
class Collider(config: ComponentFile = ComponentFile()) : Component(config)
class RigidBody(config: ComponentFile = ComponentFile(type = "rigidBody", body = "dynamic")) : Component(config)
class Light(config: ComponentFile = ComponentFile(type = "light")) : Component(config)
class Interactable(config: ComponentFile = ComponentFile(type = "interactable")) : Component(config)

object Components {
    private val behaviors = mutableMapOf<String, (ComponentFile) -> KotlinBehavior>(
        "pressurePlate" to ::PressurePlate, "door" to ::Door, "exit" to ::Exit
    )
    fun register(name: String, factory: (ComponentFile) -> KotlinBehavior) { behaviors[name] = factory }
    fun behaviorNames(): List<String> = behaviors.keys.toList()
    fun knownBehavior(name: String) = name in behaviors
    fun create(file: ComponentFile): Component = when (file.type) {
        "meshRenderer" -> MeshRenderer(file)
        "collider" -> Collider(file)
        "rigidBody" -> RigidBody(file)
        "light" -> Light(file)
        "interactable" -> Interactable(file)
        "behavior" -> behaviors[file.behavior]?.invoke(file) ?: error("Unknown behavior '${file.behavior}'")
        else -> error("Unknown component '${file.type}'")
    }
}

class PressurePlate(config: ComponentFile) : KotlinBehavior(config) {
    private val occupants = mutableSetOf<GameObject>()
    var active = false
        private set
    override fun onEnter(owner: GameObject, other: GameObject, scene: Scene) {
        if (other.component<RigidBody>()?.config?.body == "dynamic") occupants.add(other)
    }
    override fun onExit(owner: GameObject, other: GameObject, scene: Scene) { occupants.remove(other) }
    override fun onUpdate(owner: GameObject, scene: Scene, dt: Float) {
        active = occupants.any { !it.held }
    }
}

class Door(config: ComponentFile) : KotlinBehavior(config) {
    var open = false
    private var startY = 0f
    private var sounded = false
    override fun onCreate(owner: GameObject, scene: Scene) { startY = owner.transform.position.y }
    override fun onUpdate(owner: GameObject, scene: Scene, dt: Float) {
        val target = startY + if (open) config.travel else 0f
        val difference = target - owner.transform.position.y
        owner.transform.position.y += difference.coerceIn(-dt * 3f, dt * 3f)
        if (open && !sounded) scene.playSound("audio/door.wav")
        sounded = open
    }
}

class Exit(config: ComponentFile) : KotlinBehavior(config) {
    override fun onUpdate(owner: GameObject, scene: Scene, dt: Float) {
        if (!scene.completed && scene.plateActive && owner.colliderBounds()?.intersects(scene.playerBounds()) == true) {
            scene.completed = true
            scene.playSound("audio/success.wav")
        }
    }
}

data class SceneSettings(
    val spawn: List<Float> = listOf(0f, 1.8f, 6f),
    val shadows: Boolean = true,
    val shadowResolution: Int = 2048,
    val shadowBias: Float = 0.002f,
    val shadowExtent: Float = 25f
)
