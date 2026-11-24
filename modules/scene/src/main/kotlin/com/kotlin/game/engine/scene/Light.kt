package com.kotlin.game.engine.scene

/** Provides the material-independent light settings of an object. */
class Light(
    config: ComponentFile = ComponentFile(type = ComponentTypes.LIGHT),
) : Component(config)
