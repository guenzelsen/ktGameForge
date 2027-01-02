package io.github.guenzelsen.ktGameForge.scene

/**
 * A value a behavior lets each object choose, declared when the behavior is registered. Scenes store it under
 * [name] in [ComponentFile.custom] only when it differs from [default], which is a [Double], [Boolean] or [String]
 * according to [type].
 */
data class BehaviorSetting(
    val name: String,
    val type: SettingType,
    val default: Any,
) {
    init {
        require(name.isNotBlank()) { "A behavior setting needs a name" }
        require(accepts(default)) { "Default of setting '$name' is not a valid ${type.name.lowercase()}" }
    }

    /** Whether [value] can be stored for this setting. Numbers must be finite. */
    fun accepts(value: Any?): Boolean =
        when (type) {
            SettingType.NUMBER -> value is Double && value.isFinite()
            SettingType.BOOLEAN -> value is Boolean
            SettingType.TEXT -> value is String
        }

    /** The value [config] stores for this number setting, or the default. */
    fun number(config: ComponentFile): Float = (value(config) as Double).toFloat()

    /** The value [config] stores for this on/off setting, or the default. */
    fun boolean(config: ComponentFile): Boolean = value(config) as Boolean

    /** The value [config] stores for this text setting, or the default. */
    fun text(config: ComponentFile): String = value(config) as String

    private fun value(config: ComponentFile): Any = config.custom[name] ?: default

    companion object {
        /** A number setting. */
        fun number(
            name: String,
            default: Float,
        ) = BehaviorSetting(name, SettingType.NUMBER, stored(default))

        /** An on/off setting. */
        fun boolean(
            name: String,
            default: Boolean,
        ) = BehaviorSetting(name, SettingType.BOOLEAN, default)

        /** A text setting. */
        fun text(
            name: String,
            default: String,
        ) = BehaviorSetting(name, SettingType.TEXT, default)

        /**
         * The settings that [declare] reads from a new instance of [behavior], which belongs to no object. The code
         * generated for annotated settings uses it to find their defaults.
         */
        fun <T : Behavior> fromDefaults(
            behavior: String,
            create: (ComponentFile) -> T,
            declare: (T) -> List<BehaviorSetting>,
        ): List<BehaviorSetting> =
            try {
                declare(create(ComponentFile(type = ComponentTypes.BEHAVIOR, behavior = behavior)))
            } catch (error: Exception) {
                throw IllegalArgumentException(
                    "Could not read the setting defaults of behavior '$behavior': ${error.message}. Its constructor must work " +
                        "without an object; use onCreate for anything that needs one",
                    error,
                )
            }

        /** [value] as scenes store it: the shortest decimal of the float, so 0.1 does not become 0.10000000149. */
        fun stored(value: Float): Double = value.toString().toDouble()
    }
}
