package io.github.guenzelsen.ktGameForge.processor

import io.github.guenzelsen.ktGameForge.scene.SettingType

/** An annotated [property] of a behavior, which scenes store as [name]. */
internal class SettingModel(
    val name: String,
    val property: String,
    val type: SettingType,
)
