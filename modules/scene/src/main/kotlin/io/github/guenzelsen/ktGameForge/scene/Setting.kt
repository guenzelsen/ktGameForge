package io.github.guenzelsen.ktGameForge.scene

/**
 * Lets each object choose the value of a [GameBehavior]'s `Float`, `Boolean` or `String` property in the Inspector. The
 * property's initial value is the default. The object's value is set right after construction, so read it in
 * [Component.onCreate] or later, not in an initializer. To find the defaults, the engine also creates one instance that
 * never joins a scene.
 *
 * Scenes store the value under [name], or the property's name when that is blank. A property of an open class is a setting
 * of every behavior that extends it, also when it is overridden or the class comes from another module.
 */
@Target(AnnotationTarget.PROPERTY)
@Retention(AnnotationRetention.BINARY)
annotation class Setting(
    val name: String = "",
)
