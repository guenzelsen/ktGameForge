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

        /** [value] as scenes store it: the shortest decimal of the float, so 0.1 does not become 0.10000000149. */
        fun stored(value: Float): Double = value.toString().toDouble()
    }
}
