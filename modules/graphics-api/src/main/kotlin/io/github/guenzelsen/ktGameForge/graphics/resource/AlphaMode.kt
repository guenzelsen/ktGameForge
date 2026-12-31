package io.github.guenzelsen.ktGameForge.graphics.resource

/** How a surface uses the alpha of its texture and material. */
enum class AlphaMode {
    /** Alpha is ignored. */
    OPAQUE,

    /** Pixels below the cutoff are discarded, the rest are opaque. Casts cut-out shadows. */
    MASK,

    /** Mixed with what lies behind. Drawn back to front without depth writes and casts no shadow. */
    BLEND,
    ;

    /** Whether the texture's alpha affects the image. */
    val usesAlpha: Boolean get() = this != OPAQUE
}
