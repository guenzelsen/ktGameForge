package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.scene.GameModule
import java.util.ServiceLoader

/** Finds the module that the engine's KSP processor generated from the annotations in a game's code. */
internal object GeneratedGameModule {
    /** The generated module, or null for a game without annotations. */
    fun find(): GameModule? = single(ServiceLoader.load(GameModule::class.java).toList())

    /** Generated systems are ordered only among themselves, so several modules would have no defined order. */
    fun single(modules: List<GameModule>): GameModule? {
        require(modules.size <= 1) {
            "Only one Gradle module of a game can use annotations, but there are ${modules.joinToString { it.javaClass.simpleName }}"
        }
        return modules.firstOrNull()
    }
}
