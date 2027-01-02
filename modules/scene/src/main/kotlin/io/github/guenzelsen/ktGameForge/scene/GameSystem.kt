package io.github.guenzelsen.ktGameForge.scene

import io.github.guenzelsen.ktGameForge.kernel.EngineSystem
import kotlin.reflect.KClass

/**
 * Adds an [EngineSystem] to the simulation. Its constructor takes the [Scene] or nothing. Inside a phase, a game's systems
 * run after the built-in ones: later than those named in [after], earlier than those named in [before], and otherwise by
 * qualified class name. Both may name only other classes with this annotation.
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.SOURCE)
annotation class GameSystem(
    val after: Array<KClass<out EngineSystem>> = [],
    val before: Array<KClass<out EngineSystem>> = [],
)
