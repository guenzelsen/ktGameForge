package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.persistence.UserSettings
import io.github.guenzelsen.ktGameForge.persistence.UserSettingsStore

/**
 * The settings of one run: command line, then saved settings, then [defaults]. Only choices the player makes are saved,
 * so a command-line value never ends up in the file unless the player changes that setting.
 *
 * @param store null neither reads nor writes, as in smoke runs.
 * @param override puts the command-line values over the saved ones.
 */
class SettingsSession(
    private val store: UserSettingsStore?,
    defaults: UserSettings = UserSettings(),
    override: (UserSettings) -> UserSettings = { it },
) {
    private val load = store?.load(defaults)
    private var saved = load?.settings ?: defaults
    private var unsaved = false

    /** The values in force. */
    var current = override(saved)
        private set

    /** A problem reading or writing the file, or null. */
    var notice: String? = load?.problem?.let { "The saved settings could not be read ($it). Using the defaults." }
        private set

    /** Applies a choice of the player. [edit] must only change the fields that were chosen. */
    fun change(edit: (UserSettings) -> UserSettings) {
        val next = edit(current)
        if (next == current) return
        current = next
        saved = edit(saved)
        unsaved = true
    }

    /**
     * Applies [edit] to replace values that turned out not to work. The saved settings change only if they are
     * [affected] themselves, so a failing command-line value does not cost the player their own choice.
     */
    fun fallBack(
        affected: (UserSettings) -> Boolean,
        edit: (UserSettings) -> UserSettings,
    ) {
        if (affected(current)) current = edit(current)
        if (affected(saved)) {
            saved = edit(saved)
            unsaved = true
        }
    }

    /** Writes pending choices. A failure is reported in [notice] and tried again on the next call. */
    fun flush() {
        val target = store ?: return
        if (!unsaved) return
        runCatching { target.write(saved) }
            .onSuccess {
                unsaved = false
                notice = null
            }.onFailure { notice = "The settings could not be saved: ${it.message}" }
    }
}
