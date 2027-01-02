package io.github.guenzelsen.ktGameForge.processor

import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import com.google.devtools.ksp.processing.SymbolProcessorProvider

/** Creates the [GameProcessor]; KSP finds this class through its service file. */
class GameProcessorProvider : SymbolProcessorProvider {
    override fun create(environment: SymbolProcessorEnvironment): SymbolProcessor =
        GameProcessor(
            environment.codeGenerator,
            environment.logger,
            requireNotNull(environment.options[GAME_NAME_OPTION]) { "The KSP option '$GAME_NAME_OPTION' must name the game" },
        )

    companion object {
        /** Set by the engine's Gradle plugin. */
        const val GAME_NAME_OPTION = "ktGameForge.game"
    }
}
