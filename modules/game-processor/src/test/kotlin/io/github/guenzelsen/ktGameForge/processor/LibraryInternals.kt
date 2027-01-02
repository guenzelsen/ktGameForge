package io.github.guenzelsen.ktGameForge.processor

import io.github.guenzelsen.ktGameForge.scene.Behavior
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.Setting

/** Like [LibraryBase], with settings that only its own module can set. The sources under test are another module. */
abstract class LibraryInternals(
    config: ComponentFile,
) : Behavior(config) {
    @Setting
    var readable = 1f
        internal set

    @Setting
    internal var hidden = 1f
}
