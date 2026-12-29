package com.kotlin.game.engine.persistence

/** Settings read from disk; [problem] says why the file was not used, or is null. */
data class SettingsLoad(
    val settings: UserSettings,
    val problem: String? = null,
)
