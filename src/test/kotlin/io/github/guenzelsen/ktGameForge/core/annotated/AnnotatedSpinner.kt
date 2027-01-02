package io.github.guenzelsen.ktGameForge.core.annotated

import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.GameBehavior
import io.github.guenzelsen.ktGameForge.scene.Setting

/** A behavior with one setting of each type; the label has every character that source code must escape. */
@GameBehavior(AnnotatedSpinner.NAME)
internal class AnnotatedSpinner(
    config: ComponentFile,
) : AnnotatedBase(config) {
    @Setting
    var speed = 90f

    @Setting("clock\"wise$")
    var clockwise = true

    companion object {
        const val NAME = "annotated\\\"spinner$"
    }
}
