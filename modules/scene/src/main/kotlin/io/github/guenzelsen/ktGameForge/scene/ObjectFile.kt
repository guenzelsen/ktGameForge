package io.github.guenzelsen.ktGameForge.scene

/** Serialized object hierarchy and component data. */
data class ObjectFile(
    val id: String = "",
    val name: String = "GameObject",
    val position: List<Float> = listOf(0f, 0f, 0f),
    val rotation: List<Float> = listOf(0f, 0f, 0f),
    val scale: List<Float> = listOf(1f, 1f, 1f),
    val geometry: GeometryFile? = null,
    val texture: String? = null,
    val children: List<ObjectFile> = emptyList(),
    val components: List<ComponentFile> = emptyList(),
    val prefabSourceId: String? = null,
    val prefabLink: PrefabLink? = null,
)
