package io.github.guenzelsen.ktGameForge.gameplay

/** What the settings menu can ask the application to do. */
class SettingsMenuActions(
    val setMasterVolume: (Float) -> Unit,
    val setEffectsVolume: (Float) -> Unit,
    val setMusicVolume: (Float) -> Unit,
    val setMouseSensitivity: (Float) -> Unit,
    val setFullscreen: (Boolean) -> Unit,
    val setVsync: (Boolean) -> Unit,
    val setAntiAliasing: (Int) -> Unit,
    val rebind: (String) -> Unit,
    val resetBindings: () -> Unit,
    val back: () -> Unit,
)
