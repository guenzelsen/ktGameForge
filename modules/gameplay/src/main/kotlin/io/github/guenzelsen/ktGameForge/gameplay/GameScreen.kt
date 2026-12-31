package io.github.guenzelsen.ktGameForge.gameplay

/** The screens of the standalone game. */
enum class GameScreen {
    /** Shown on launch; the simulation does not run. */
    TITLE,

    /** The world runs and the player is in control. */
    PLAYING,

    /** The world is frozen behind the pause menu. */
    PAUSED,

    /** A level with a successor is solved; the world is frozen behind the screen that leads to it. */
    LEVEL_COMPLETE,

    /** Asks before a new game replaces the saved one. */
    CONFIRM_NEW_GAME,

    /** Volumes, display and key bindings, opened from the title or pause screen. */
    SETTINGS,

    /** The puzzle is solved; the world is frozen behind the completion screen. */
    COMPLETE,
}
