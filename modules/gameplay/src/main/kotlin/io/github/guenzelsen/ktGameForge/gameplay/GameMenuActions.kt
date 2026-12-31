package io.github.guenzelsen.ktGameForge.gameplay

/** What the game menus can ask the application to do. */
class GameMenuActions(
    val continueGame: () -> Unit,
    val newGame: () -> Unit,
    val confirmNewGame: () -> Unit,
    val cancelNewGame: () -> Unit,
    val resume: () -> Unit,
    val nextLevel: () -> Unit,
    val restartCheckpoint: () -> Unit,
    val restartLevel: () -> Unit,
    val openSettings: () -> Unit,
    val quit: () -> Unit,
)
