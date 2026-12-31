package io.github.guenzelsen.ktGameForge.assets

/** Stable catalog identity and import metadata for one source asset. */
data class ProjectAsset(
    val id: String,
    val name: String,
    val type: String,
    val path: String,
    val source: String = path,
    val settings: Map<String, String> = emptyMap(),
    val meshNames: List<String> = emptyList(),
)
