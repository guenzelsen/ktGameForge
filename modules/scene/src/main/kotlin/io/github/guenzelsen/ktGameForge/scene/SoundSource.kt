package io.github.guenzelsen.ktGameForge.scene

/**
 * Makes its object emit [ComponentFile.sound] while the game runs, fading out at [ComponentFile.range]. It only holds
 * settings; the application plays it.
 */
class SoundSource(
    config: ComponentFile = ComponentFile(type = ComponentTypes.SOUND_SOURCE),
) : Component(config)
