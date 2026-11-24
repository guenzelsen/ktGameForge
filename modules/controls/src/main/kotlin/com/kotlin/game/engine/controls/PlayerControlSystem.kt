package com.kotlin.game.engine.controls

import com.kotlin.game.engine.input.api.InputState
import com.kotlin.game.engine.kernel.EngineSystem
import com.kotlin.game.engine.kernel.Phase
import com.kotlin.game.engine.kernel.SystemScheduler

/**
 * Turns input into the player's movement intent before physics runs, and moves the camera to the simulated eye
 * afterwards. While [enabled] is false (for example a single step in Pause) the intent is cleared instead.
 */
class PlayerControlSystem(
    private val controller: PlayerController,
    private val input: InputState,
) : EngineSystem {
    /** Whether input may drive the player during the next step. */
    var enabled = true

    override fun install(scheduler: SystemScheduler) {
        scheduler.on(Phase.PRE_PHYSICS) { dt -> controller.update(dt, uiBusy = !enabled || !input.isCursorLocked) }
        scheduler.on(Phase.POST) { controller.syncCamera() }
    }
}
