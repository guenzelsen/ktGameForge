package io.github.guenzelsen.ktGameForge.gameplay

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

    /** Shows the level or completion screen; ignored outside [GameScreen.PLAYING]. */
    fun complete(hasNextLevel: Boolean = false) {
        if (screen == GameScreen.PLAYING) screen = if (hasNextLevel) GameScreen.LEVEL_COMPLETE else GameScreen.COMPLETE
    }

    private var returnTo = initial

    /** Asks before starting over, from the title or pause screen. */
    fun confirmNewGame() {
        openFromMenu(GameScreen.CONFIRM_NEW_GAME)
    }

    /** Opens the settings from the title or pause screen. */
    fun openSettings() {
        openFromMenu(GameScreen.SETTINGS)
    }

    /** Returns from the settings to the screen that opened them. */
    fun closeSettings() {
        if (screen == GameScreen.SETTINGS) screen = returnTo
    }

    private fun openFromMenu(next: GameScreen) {
        if (screen == GameScreen.TITLE || screen == GameScreen.PAUSED) {
            returnTo = screen
            screen = next
        }
    }

    /** Returns from the confirmation to the screen that asked for it. */
    fun cancelNewGame() {
        if (screen == GameScreen.CONFIRM_NEW_GAME) screen = returnTo
    }

    /**
     * Escape toggles the pause menu and leaves the settings and the new-game question; [completed] moves a running game to the level screen when [hasNextLevel], and to the
     * completion screen otherwise. Completion wins over Escape in the same frame, so pausing cannot hide a finished level.
     */
    fun update(
        escapePressed: Boolean,
        completed: Boolean,
        hasNextLevel: Boolean = false,
    ) {
        if (completed) complete(hasNextLevel)
        if (escapePressed) {
            when (screen) {
                GameScreen.PLAYING -> pause()
                GameScreen.PAUSED -> resume()
                GameScreen.CONFIRM_NEW_GAME -> cancelNewGame()
                GameScreen.SETTINGS -> closeSettings()
                else -> Unit
            }
        }
    }
}
