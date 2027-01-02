package io.github.guenzelsen.ktGameForge.processor

import com.google.devtools.ksp.symbol.KSFile
import io.github.guenzelsen.ktGameForge.input.api.InputActionDeclaration

/** One [entry] of the annotated enum [enumName] with the action it declares. */
internal class ActionModel(
    val enumName: String,
    val entry: String,
    val declaration: InputActionDeclaration,
    val file: KSFile?,
)
