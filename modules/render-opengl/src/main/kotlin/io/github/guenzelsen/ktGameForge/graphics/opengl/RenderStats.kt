package io.github.guenzelsen.ktGameForge.graphics.opengl

/** Counts actual scene GL submissions, including shadows/skybox/outlines; excludes ImGui. */
object RenderStats {
    private const val INDICES_PER_TRIANGLE = 3
    var drawCalls = 0
        private set
    var triangles = 0
        private set

    /** Clears accumulated state. */
    fun reset() {
        drawCalls = 0
        triangles = 0
    }

    /** Adds one indexed draw to frame statistics. */
    fun record(indices: Int) {
        drawCalls++
        triangles += indices / INDICES_PER_TRIANGLE
    }
}
