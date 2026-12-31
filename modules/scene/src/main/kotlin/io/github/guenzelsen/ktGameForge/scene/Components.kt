package io.github.guenzelsen.ktGameForge.scene

/** Creates runtime components from serialized settings. */
object Components {
    private val behaviors = mutableMapOf<String, (ComponentFile) -> Behavior>()

    private val declaredSettings = mutableMapOf<String, List<BehaviorSetting>>()

    /** Registers a behavior factory and the settings it declares for scene loading. */
    fun register(
        name: String,
        factory: (ComponentFile) -> Behavior,
        settings: List<BehaviorSetting> = emptyList(),
    ) {
        require(settings.map { it.name }.distinct().size == settings.size) { "Behavior '$name' declares a setting twice" }
        behaviors[name] = factory
        declaredSettings[name] = settings
    }

    /** The settings declared by a behavior, in declaration order. */
    fun settings(behavior: String): List<BehaviorSetting> = declaredSettings[behavior].orEmpty()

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
