package io.github.guenzelsen.ktGameForge.animation

/** What a clip does when playback reaches an end. */
enum class LoopMode {
    /** Stops at the end. */
    ONCE,

    /** Restarts from the beginning. */
    LOOP,

    /** Reverses direction at each end. */
    PING_PONG,
}
