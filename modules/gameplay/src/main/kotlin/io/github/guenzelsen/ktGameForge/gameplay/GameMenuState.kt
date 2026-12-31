package io.github.guenzelsen.ktGameForge.gameplay

/** What the game menus show. */
class GameMenuState(
    val screen: GameScreen,
    val title: String,
    /** The current input bindings. */
    val controls: String,
    val completionText: String,
    val hasCheckpoint: Boolean,
    /** Whether there is saved progress that Continue resumes and a new game would replace. */
    val hasSave: Boolean,
    /** A save or level problem to tell the player about, or null. */
    val notice: String?,
)
