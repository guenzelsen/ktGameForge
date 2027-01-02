package io.github.guenzelsen.ktGameForge.processor

import com.google.devtools.ksp.symbol.KSFile

/** An annotated system; [takesScene] tells which of the two allowed constructors it has. */
internal class SystemModel(
    val order: Int,
    val className: String,
    val takesScene: Boolean,
    val file: KSFile?,
)
