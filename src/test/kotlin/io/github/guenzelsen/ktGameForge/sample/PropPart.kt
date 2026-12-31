package io.github.guenzelsen.ktGameForge.sample

/** One box of a prop: a unit cube placed with [translation] and stretched to [size]; children inherit its transform. */
class PropPart(
    val name: String,
    val translation: List<Float> = listOf(0f, 0f, 0f),
    val size: List<Float> = listOf(1f, 1f, 1f),
    val children: List<PropPart> = emptyList(),
)
