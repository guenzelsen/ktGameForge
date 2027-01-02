package io.github.guenzelsen.ktGameForge.scene

/**
 * Registers a [Behavior] that scene files and the editor know as [name]. The class needs a constructor that takes only
 * a [ComponentFile]. Scenes store the name, so renaming it needs them converted.
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.SOURCE)
annotation class GameBehavior(
    val name: String,
)
