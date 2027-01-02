package io.github.guenzelsen.ktGameForge.input.api

/**
 * The state of a game's own input actions during a simulation step. Nothing is down while the game does not have the
 * player's input, for example in menus. An action the game never declared is an error.
 */
interface ActionInput {
    /** Whether [action] is held, or was pressed since the previous step. */
    fun isDown(action: Enum<*>): Boolean

    /** Whether [action] was pressed since the previous step. True for exactly one step per press. */
    fun justPressed(action: Enum<*>): Boolean

    /** What the player presses for [action], for prompts. */
    fun label(action: Enum<*>): String

    companion object {
        /** Reports nothing, for a simulation without a player. */
        val IDLE =
            object : ActionInput {
                override fun isDown(action: Enum<*>) = false

                override fun justPressed(action: Enum<*>) = false

                override fun label(action: Enum<*>) = ""
            }
    }
}
