package io.github.guenzelsen.ktGameForge.processor

import io.github.guenzelsen.ktGameForge.scene.Behavior
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.Setting

/** A base class that sources under test only see compiled, like one from a library. */
abstract class LibraryBase(
    config: ComponentFile,
) : Behavior(config) {
    @Setting("stored")
    open var inherited = 1f
}
