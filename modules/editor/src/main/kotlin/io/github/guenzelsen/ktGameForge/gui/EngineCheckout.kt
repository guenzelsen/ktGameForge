package io.github.guenzelsen.ktGameForge.gui

import io.github.guenzelsen.ktGameForge.assets.GameTemplate
import java.nio.file.Path
import kotlin.io.path.toPath

/** Finds the engine checkout that games with their own code build against. */
object EngineCheckout {
    /** The checkout the running engine was built in, or null when it runs without one, such as from a copied distribution. */
    fun find(): Path? =
        EngineCheckout::class.java.protectionDomain.codeSource
            ?.location
            ?.toURI()
            ?.toPath()
            ?.let(::above)

    /** The closest parent of [path] that is an engine checkout. */
    fun above(path: Path): Path? = generateSequence(path) { it.parent }.firstOrNull(GameTemplate::isEngineCheckout)
}
