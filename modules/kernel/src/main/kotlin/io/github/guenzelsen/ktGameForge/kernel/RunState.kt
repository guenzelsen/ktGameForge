package io.github.guenzelsen.ktGameForge.kernel

/** The run mode of the application and a pending single-step request, shared by frontends and the application loop. */
class RunState {
    var mode = RunMode.EDIT

    /** Whether one simulation step was requested while paused. */
    var stepRequested = false
        private set

    /** Asks for one step; only honoured while [mode] is [RunMode.PAUSED]. */
    fun requestStep() {
        if (mode == RunMode.PAUSED) stepRequested = true
    }

    /** Returns whether a step was requested, and clears the request. */
    fun consumeStep(): Boolean = stepRequested.also { stepRequested = false }

    /** Clears a pending step request. */
    fun clearStep() {
        stepRequested = false
    }
}
