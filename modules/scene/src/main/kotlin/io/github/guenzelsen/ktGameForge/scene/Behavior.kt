package io.github.guenzelsen.ktGameForge.scene

/** Base class for scene behaviors. */
open class Behavior(
    config: ComponentFile,
) : Component(config) {
    /** The value of the declared number setting [name] for this object. */
    protected fun number(name: String): Float = (value(name, SettingType.NUMBER) as Double).toFloat()

    /** The value of the declared on/off setting [name] for this object. */
    protected fun boolean(name: String): Boolean = value(name, SettingType.BOOLEAN) as Boolean

    /** The value of the declared text setting [name] for this object. */
    protected fun text(name: String): String = value(name, SettingType.TEXT) as String

    private fun value(
        name: String,
        type: SettingType,
    ): Any {
        val setting =
            requireNotNull(Components.settings(config.behavior).firstOrNull { it.name == name && it.type == type }) {
                "Behavior '${config.behavior}' declares no ${type.name.lowercase()} setting '$name'"
            }
        return config.custom[name] ?: setting.default
    }
}
