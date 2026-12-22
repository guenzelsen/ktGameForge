package com.kotlin.game.engine.scene

/** Creates runtime components from serialized settings. */
object Components {
    private val behaviors = mutableMapOf<String, (ComponentFile) -> KotlinBehavior>()

    /** Registers a behavior factory for scene loading. */
    fun register(
        name: String,
        factory: (ComponentFile) -> KotlinBehavior,
    ) {
        behaviors[name] = factory
    }

    /** Returns names available to the editor. */
    fun behaviorNames(): List<String> = behaviors.keys.toList()

    /** Checks whether a behavior name is registered. */
    fun knownBehavior(name: String) = name in behaviors

    /** Creates the component described by [file]. */
    fun create(file: ComponentFile): Component =
        when (file.type) {
            ComponentTypes.MESH_RENDERER -> MeshRenderer(file)
            ComponentTypes.COLLIDER -> Collider(file)
            ComponentTypes.RIGID_BODY -> RigidBody(file)
            ComponentTypes.LIGHT -> Light(file)
            ComponentTypes.INTERACTABLE -> Interactable(file)
            ComponentTypes.ANIMATOR -> Animator(file)
            ComponentTypes.SOUND_SOURCE -> SoundSource(file)
            ComponentTypes.BEHAVIOR -> behaviors[file.behavior]?.invoke(file) ?: error("Unknown behavior '${file.behavior}'")
            else -> error("Unknown component '${file.type}'")
        }
}
