package io.github.guenzelsen.ktGameForge.gameplay

/** One rebindable action in the settings menu; [conflict] names what else uses its key, or is null. */
class BindingRow(
    val action: String,
    val name: String,
    val key: String,
    val conflict: String?,
)
