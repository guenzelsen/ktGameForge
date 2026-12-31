package io.github.guenzelsen.ktGameForge.controls

import io.github.guenzelsen.ktGameForge.input.api.InputState
import io.github.guenzelsen.ktGameForge.kernel.EngineSystem
import io.github.guenzelsen.ktGameForge.kernel.Phase
import io.github.guenzelsen.ktGameForge.kernel.SystemScheduler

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
