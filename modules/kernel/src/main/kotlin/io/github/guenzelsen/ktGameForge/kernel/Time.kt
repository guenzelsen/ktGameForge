package io.github.guenzelsen.ktGameForge.kernel

/** Tracks frame timing for the main loop. */
object Time {
    private const val NANOSECONDS_PER_SECOND = 1_000_000_000.0

    var deltaTime: Float = 0.0f
        private set
    private var lastTime = 0L

    /** Initializes the frame timer. */
    fun init() {
        lastTime = System.nanoTime()
    }

    /** Measures elapsed time since the previous frame. */
    fun update() {
        val currentTime = System.nanoTime()
        deltaTime = ((currentTime - lastTime) / NANOSECONDS_PER_SECOND).toFloat()
        lastTime = currentTime
    }
}
