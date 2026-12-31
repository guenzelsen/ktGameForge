package io.github.guenzelsen.ktGameForge.animation

/** A named set of transform tracks lasting [duration] seconds. Shared by imported and editor-authored animation. */
data class AnimationClip(
    val name: String = "clip",
    val duration: Float = 1f,
    val tracks: List<Track> = emptyList(),
    val events: List<ClipEvent> = emptyList(),
)
