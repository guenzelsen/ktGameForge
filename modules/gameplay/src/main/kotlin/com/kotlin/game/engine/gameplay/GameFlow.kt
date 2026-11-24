package com.kotlin.game.engine.gameplay

/**
 * Tracks which [GameScreen] the standalone game shows. Only [GameScreen.PLAYING] advances the simulation.
 *
 * [update] applies the two events the application observes each frame: the Escape key and the puzzle completing.
 * Menu buttons call the other functions directly.
 */
class GameFlow(
    initial: GameScreen = GameScreen.TITLE,
) {
    var screen = initial
        private set

    /** True when the simulation should advance and the player controls the character. */
    val running: Boolean get() = screen == GameScreen.PLAYING

    /** Leaves the title screen, resumes from pause, or restarts after completion. */
    fun play() {
        screen = GameScreen.PLAYING
    }

    /** Opens the pause menu if the game is running. */
    fun pause() {
        if (screen == GameScreen.PLAYING) screen = GameScreen.PAUSED
    }

    /** Closes the pause menu. */
    fun resume() {
        if (screen == GameScreen.PAUSED) screen = GameScreen.PLAYING
    }

    /** Shows the completion screen; ignored outside [GameScreen.PLAYING]. */
    fun complete() {
        if (screen == GameScreen.PLAYING) screen = GameScreen.COMPLETE
    }

    /** Escape toggles the pause menu; [completed] moves a running game to the completion screen. */
    fun update(
        escapePressed: Boolean,
        completed: Boolean,
    ) {
        if (escapePressed) {
            when (screen) {
                GameScreen.PLAYING -> pause()
                GameScreen.PAUSED -> resume()
                else -> Unit
            }
        }
        if (completed) complete()
    }
}
