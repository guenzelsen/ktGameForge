package io.github.guenzelsen.ktGameForge.persistence

import com.google.gson.Gson
import io.github.guenzelsen.ktGameForge.io.AtomicFiles
import java.nio.file.Files
import java.nio.file.Path

/** The settings file at [path]. */
class UserSettingsStore(
    private val path: Path,
) {
    private val gson = Gson()

    /** Reads the file without changing it; a missing or damaged file gives [defaults]. */
    fun load(defaults: UserSettings = UserSettings()): SettingsLoad {
        if (!Files.exists(path)) return SettingsLoad(defaults)
        return runCatching {
            val settings = requireNotNull(gson.fromJson(Files.readString(path), UserSettings::class.java)) { "The file is empty" }
            settings.validate()
            SettingsLoad(settings)
        }.getOrElse { SettingsLoad(defaults, it.message ?: "Unreadable settings file") }
    }

    /** Atomically replaces the file. */
    fun write(settings: UserSettings) {
        path.parent?.let(Files::createDirectories)
        AtomicFiles.write(path, gson.toJson(settings))
    }
}
