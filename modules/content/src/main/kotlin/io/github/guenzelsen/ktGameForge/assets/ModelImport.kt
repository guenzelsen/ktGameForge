package io.github.guenzelsen.ktGameForge.assets

/** Result of importing a model: the catalog entry plus warnings about data that is stored but not rendered yet. */
data class ModelImport(
    val asset: ProjectAsset,
    val warnings: List<String>,
)
