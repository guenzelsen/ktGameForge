package com.kotlin.game.engine.gameplay

import com.kotlin.game.engine.scene.BehaviorTypes
import com.kotlin.game.engine.scene.Components

/** Registers the sample game's behaviors so scene files can name them. Call before loading a scene. */
object GameplayModule {
    /** Makes the pressure plate, door, exit, checkpoint, and moving platform behaviors available. */
    fun register() {
        Components.register(BehaviorTypes.PRESSURE_PLATE, ::PressurePlate)
        Components.register(BehaviorTypes.DOOR, ::Door)
        Components.register(BehaviorTypes.EXIT, ::Exit)
        Components.register(BehaviorTypes.CHECKPOINT, ::Checkpoint)
        Components.register(BehaviorTypes.MOVING_PLATFORM, ::MovingPlatform)
    }
}
