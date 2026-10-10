package com.kotlin.game.engine.scene

/** Text shown until the referenced door opens; a missing door is a validation error. */
data class ObjectiveSettings(val text: String, val doorId: String? = null)
