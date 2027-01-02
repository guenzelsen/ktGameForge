package io.github.guenzelsen.ktGameForge.processor

import com.google.devtools.ksp.symbol.KSFile

/** An annotated behavior: its [name] in scene files, its class and its settings. */
internal class BehaviorModel(
    val name: String,
    val className: String,
    val settings: List<SettingModel>,
    val file: KSFile?,
)
