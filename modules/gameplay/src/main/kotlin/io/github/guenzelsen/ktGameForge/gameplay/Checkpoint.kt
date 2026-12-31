package io.github.guenzelsen.ktGameForge.gameplay

import io.github.guenzelsen.ktGameForge.scene.Behavior
import io.github.guenzelsen.ktGameForge.scene.ComponentFile

/** Marks a player restart point; the sample coordinator records overlaps. */
class Checkpoint(
    config: ComponentFile,
) : Behavior(config)
