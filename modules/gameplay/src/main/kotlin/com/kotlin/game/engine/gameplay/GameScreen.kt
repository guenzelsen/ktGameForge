package com.kotlin.game.engine.gameplay

/** The screens of the standalone game. */
enum class GameScreen {
    /** Shown on launch; the simulation does not run. */
    TITLE,

    /** The world runs and the player is in control. */
    PLAYING,

    /** The world is frozen behind the pause menu. */
    PAUSED,

    /** The puzzle is solved; the world is frozen behind the completion screen. */
    COMPLETE,
}
