package io.github.guenzelsen.ktGameForge.core.annotated

import io.github.guenzelsen.ktGameForge.scene.Behavior
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.Setting

/** Gives its setting to the behaviors that extend it. */
internal abstract class AnnotatedBase(
    config: ComponentFile,
) : Behavior(config) {
    @Setting
    var label = "spin"
}
