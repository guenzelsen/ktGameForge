package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.gameplay.GameFlow
import io.github.guenzelsen.ktGameForge.gameplay.GameScreen
import io.github.guenzelsen.ktGameForge.gameplay.api.GameplayStatus
import io.github.guenzelsen.ktGameForge.persistence.GameSaves
import io.github.guenzelsen.ktGameForge.persistence.SaveGame
import io.github.guenzelsen.ktGameForge.persistence.SaveLoad

/**
 * Runs the game across levels: what the menu actions do, and when progress is saved.
 *
 * Actions that replace the scene are queued and run by [applyPending] between frames, never from inside a menu or a
 * component update.
 *
 * @param levels the level scenes in order; empty when a single scene is played.
 * @param saves null turns saving off, as do an absent [projectId] and an empty [levels].
 * @param nanoTime a monotonic clock that spaces out retries of a failed write.
 */
class GameDirector(
    val flow: GameFlow,
    private val levels: List<String>,
    saves: GameSaves?,
    private val projectId: String?,
    private val loadLevel: (String) -> Unit,
    private val restartScene: () -> Unit,
    private val status: () -> GameplayStatus,
    private val teleport: (List<Float>) -> Unit,
    private val nanoTime: () -> Long = System::nanoTime,
) {
    private companion object {
        const val RETRY_NANOS = 5_000_000_000L
    }

    private val saves = saves?.takeIf { projectId != null && levels.isNotEmpty() }
    private var levelIndex = 0
    private var pending: (() -> Unit)? = null

    /** The progress that belongs on disk; null when there should be no save. */
    private var progress: SaveGame? = null

    /** The progress last read from or written to disk. Differs from [progress] while a write or removal has failed. */
    private var stored: SaveGame? = null
    private var lastAttempt = 0L

    private var levelNotice: String? = null
    private var saveNotice: String? = null

    /** A save or level problem to show the player, or null. */
    val notice: String? get() = listOfNotNull(levelNotice, saveNotice).joinToString("\n").ifEmpty { null }

    val hasSave: Boolean get() = progress != null

    private val hasNextLevel: Boolean get() = levelIndex < levels.lastIndex

    init {
        when (val load = this.saves?.load(checkNotNull(projectId))) {
            is SaveLoad.Found -> {
                stored = load.save
                progress = load.save
            }
            is SaveLoad.Corrupt -> levelNotice = "The saved game is damaged (${load.reason}). Starting a new game replaces it."
            else -> Unit
        }
    }

    /** Runs the queued scene change, if any. Call between frames. */
    fun applyPending() {
        val action = pending ?: return
        pending = null
        runCatching(action).onFailure { levelNotice = "Could not load the level: ${it.message}" }
    }

    /** Applies Escape and level completion to the screens and saves newly reached progress. */
    fun update(
        escapePressed: Boolean,
        completed: Boolean,
    ) {
        val before = flow.screen
        // Recorded before the screen changes: the last step may have reached a checkpoint just as the player pauses.
        if (flow.running && levels.isNotEmpty()) {
            status().checkpointId?.let { record(SaveGame(levels[levelIndex], it)) }
        }
        flow.update(escapePressed, completed, hasNextLevel)
        if (flow.screen != before) {
            // Escape resumed the game or declined a new one, so an earlier failure no longer matters.
            if (flow.running || before == GameScreen.CONFIRM_NEW_GAME) levelNotice = null
            when (flow.screen) {
                // Saved on completion, so quitting on this screen keeps the progress.
                GameScreen.LEVEL_COMPLETE -> record(SaveGame(levels[levelIndex + 1]))
                GameScreen.COMPLETE -> record(null)
                else -> Unit
            }
        }
        if (nanoTime() - lastAttempt >= RETRY_NANOS) store()
    }

    /** Saves what the last step reached and retries a failed write. Call once when the game closes, before the scene is released. */
    fun close(completed: Boolean) {
        update(escapePressed = false, completed)
        store()
    }

    /** Resumes the saved level and checkpoint. */
    fun continueGame() {
        pending = {
            progress?.let(::resume)
        }
    }

    /** Starts over from the first level, asking first if that would replace saved progress. */
    fun newGame() {
        if (hasSave) flow.confirmNewGame() else startNewGame()
    }

    /** Returns from the new-game confirmation and dismisses a level error shown there. */
    fun cancelNewGame() {
        flow.cancelNewGame()
        levelNotice = null
    }

    /** Closes the pause menu and dismisses a level error shown there. */
    fun resume() {
        flow.resume()
        levelNotice = null
    }

    /** Starts over from the first level, replacing saved progress. */
    fun startNewGame() {
        pending = {
            open(0)
            levelNotice = null
            levels.firstOrNull()?.let { record(SaveGame(it)) }
            flow.play()
        }
    }

    /** Loads the level after the one just completed. */
    fun nextLevel() {
        pending = {
            open(levelIndex + 1)
            levelNotice = null
            flow.play()
        }
    }

    /** Rebuilds the current level from its start, forgetting its checkpoint. */
    fun restartLevel() {
        pending = {
            restartScene()
            levelNotice = null
            levels.getOrNull(levelIndex)?.let { record(SaveGame(it)) }
            flow.play()
        }
    }

    /** Rebuilds the current level and returns the player to the last checkpoint, or the spawn without one. */
    fun restartCheckpoint() {
        pending = {
            val checkpoint = status().checkpointSpawn
            val checkpointId = status().checkpointId
            restartScene()
            levelNotice = null
            checkpoint?.let {
                status().restoreCheckpoint(it, checkpointId)
                teleport(it)
            }
            flow.play()
        }
    }

    private fun resume(save: SaveGame) {
        val index = levels.indexOf(save.level)
        open(index.coerceAtLeast(0))
        levelNotice = null
        if (index < 0) {
            levelNotice = "The saved level no longer exists, so the game starts at the first level."
            record(SaveGame(levels.first()))
        } else if (save.checkpointId != null) {
            val spawn = status().resumeAt(save.checkpointId!!)
            if (spawn == null) {
                levelNotice = "The saved checkpoint no longer exists, so the level starts from the beginning."
                record(SaveGame(save.level))
            } else {
                teleport(spawn)
            }
        }
        flow.play()
    }

    private fun open(index: Int) {
        if (levels.isEmpty()) {
            restartScene()
        } else {
            loadLevel(levels[index])
            levelIndex = index
        }
    }

    /** Makes [reached] the progress that belongs on disk; null removes the save. Unchanged progress is not written again. */
    private fun record(reached: SaveGame?) {
        if (saves == null || reached == progress) return
        progress = reached
        store()
    }

    /** Brings the disk up to date with [progress]. A failure is shown to the player and must not stop the game. */
    private fun store() {
        val store = saves ?: return
        val target = progress
        if (target == stored) {
            saveNotice = null
            return
        }
        lastAttempt = nanoTime()
        val id = checkNotNull(projectId)
        runCatching { if (target == null) store.delete(id) else store.write(id, target) }
            .onSuccess {
                stored = target
                saveNotice = null
            }.onFailure {
                val problem = if (target == null) "The saved game could not be removed" else "Progress could not be saved"
                saveNotice = "$problem: ${it.message}"
            }
    }
}
