package io.github.guenzelsen.ktGameForge.core.annotated

import io.github.guenzelsen.ktGameForge.scene.Behavior
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.GameBehavior

@GameBehavior(AnnotatedExport.NAME)
internal class AnnotatedExport(
    config: ComponentFile,
) : Behavior(config) {
    companion object {
        const val NAME = "annotatedExport"
    }
}
