package io.github.guenzelsen.ktGameForge.persistence

import com.google.gson.Gson
import io.github.guenzelsen.ktGameForge.io.AtomicFiles
import java.nio.file.Files
import java.nio.file.Path
import kotlin.uuid.Uuid

/** One save file per project ID inside [directory]. */
class GameSaves(
    private val directory: Path,
) {
    private val gson = Gson()

    /** Reads the save of [projectId] without changing it. */
    fun load(projectId: String): SaveLoad {
        val path = path(projectId)
        if (!Files.exists(path)) return SaveLoad.Missing
        return runCatching {
            val save = requireNotNull(gson.fromJson(Files.readString(path), SaveGame::class.java)) { "The file is empty" }
            require(save.version == SaveGame.CURRENT_VERSION) { "Unsupported save version ${save.version}" }
            // Gson leaves a missing field null despite the declared type.
            @Suppress("USELESS_CAST")
            require(!(save.level as String?).isNullOrBlank()) { "No level recorded" }
            SaveLoad.Found(save)
        }.getOrElse { SaveLoad.Corrupt(it.message ?: "Unreadable save file") }
    }

    /** Atomically replaces the save of [projectId]. */
    fun write(
        projectId: String,
        save: SaveGame,
    ) {
        Files.createDirectories(directory)
        AtomicFiles.write(path(projectId), gson.toJson(save))
    }

    /** Removes the save of [projectId], if any. */
    fun delete(projectId: String) {
        Files.deleteIfExists(path(projectId))
    }

    /** The ID becomes a file name, so only a UUID is accepted. */
    private fun path(projectId: String) = directory.resolve("${Uuid.parse(projectId)}.json")
}
