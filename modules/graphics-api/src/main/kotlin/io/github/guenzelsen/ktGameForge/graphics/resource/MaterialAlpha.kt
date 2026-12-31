package io.github.guenzelsen.ktGameForge.graphics.resource

/** The transparency settings of a material. [opacity] scales the texture's alpha; [cutoff] applies to masks only. */
data class MaterialAlpha(
    val mode: AlphaMode = AlphaMode.OPAQUE,
    val cutoff: Float = DEFAULT_CUTOFF,
    val opacity: Float = 1f,
) {
    companion object {
        const val DEFAULT_CUTOFF = 0.5f
    }
}
