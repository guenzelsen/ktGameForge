package io.github.guenzelsen.ktGameForge.scene

/** Source identity and last synchronized source document for a linked prefab root. */
data class PrefabLink(
    val asset: String,
    val base: ObjectFile,
)
