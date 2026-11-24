package com.kotlin.game.engine.gameplay

/** What the game menus can ask the application to do. */
class GameMenuActions(
    val start: () -> Unit,
    val resume: () -> Unit,
    val restartCheckpoint: () -> Unit,
    val restartGame: () -> Unit,
    val quit: () -> Unit,
)
