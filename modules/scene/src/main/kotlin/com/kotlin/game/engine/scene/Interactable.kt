package com.kotlin.game.engine.scene

/** Marks an object as available for player interaction. */
class Interactable(
    config: ComponentFile = ComponentFile(type = ComponentTypes.INTERACTABLE),
) : Component(config)
