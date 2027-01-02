package io.github.guenzelsen.ktGameForge.processor

import io.github.guenzelsen.ktGameForge.scene.Behavior
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.Setting

/** Like [LibraryBase], with a setting that only subclasses can set. */
abstract class LibrarySetter(
    config: ComponentFile,
) : Behavior(config) {
    @Setting
    open var guarded = 1f
        protected set
}
