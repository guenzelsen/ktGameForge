package com.kotlin.game.engine.gameplay

import com.kotlin.game.engine.scene.ComponentFile
import com.kotlin.game.engine.scene.KotlinBehavior

/** Marks a player restart point; the sample coordinator records overlaps. */
class Checkpoint(
    config: ComponentFile,
) : KotlinBehavior(config)
