package io.github.guenzelsen.ktGameForge.graphics.opengl

import org.lwjgl.opengl.GL15
import org.lwjgl.opengl.GL33

/**
 * Measures GPU time of a bracketed command range with `GL_TIME_ELAPSED` queries.
 *
 * Queries rotate through a small ring and are read only once available, so measuring never stalls the CPU;
 * [lastMilliseconds] therefore lags the current frame by a few frames.
 */
class OpenGlGpuTimer : AutoCloseable {
    private companion object {
        const val QUERY_RING = 4
        const val NANOSECONDS_PER_MILLISECOND = 1_000_000.0
    }

    private val queries = IntArray(QUERY_RING).also(GL15::glGenQueries)
    private val pending = BooleanArray(QUERY_RING)
    private var next = 0
    private var active = false

    /** GPU milliseconds of the newest completed range, or null before any range completed. */
    var lastMilliseconds: Double? = null
        private set

    /** Starts timing unless the next query in the ring is still in flight. */
    fun begin() {
        collect()
        if (pending[next]) return
        GL15.glBeginQuery(GL33.GL_TIME_ELAPSED, queries[next])
        active = true
    }

    /** Ends the range started by [begin]. */
    fun end() {
        if (!active) return
        GL15.glEndQuery(GL33.GL_TIME_ELAPSED)
        pending[next] = true
        next = (next + 1) % QUERY_RING
        active = false
    }

    private fun collect() {
        for (offset in 1..QUERY_RING) {
            val index = (next + offset) % QUERY_RING
            if (!pending[index]) continue
            if (GL15.glGetQueryObjecti(queries[index], GL15.GL_QUERY_RESULT_AVAILABLE) == GL15.GL_FALSE) continue
            lastMilliseconds = GL33.glGetQueryObjectui64(queries[index], GL15.GL_QUERY_RESULT) / NANOSECONDS_PER_MILLISECOND
            pending[index] = false
        }
    }

    override fun close() = GL15.glDeleteQueries(queries)
}
