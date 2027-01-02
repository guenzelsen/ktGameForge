package io.github.guenzelsen.ktGameForge.scene

/** Base class for scene behaviors. */
open class Behavior(
    config: ComponentFile,
) : Component(config) {
    /** The value of the declared number setting [name] for this object. */
    protected fun number(name: String): Float = setting(name, SettingType.NUMBER).number(config)

    /** The value of the declared on/off setting [name] for this object. */
    protected fun boolean(name: String): Boolean = setting(name, SettingType.BOOLEAN).boolean(config)

    /** The value of the declared text setting [name] for this object. */
    protected fun text(name: String): String = setting(name, SettingType.TEXT).text(config)

    private fun setting(
        name: String,
        type: SettingType,
    ): BehaviorSetting =
        requireNotNull(Components.settings(config.behavior).firstOrNull { it.name == name && it.type == type }) {
            "Behavior '${config.behavior}' declares no ${type.name.lowercase()} setting '$name'"
        }
}
