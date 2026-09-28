package com.kotlin.game.engine.graphics

/** Counts actual scene GL submissions, including shadows/skybox/outlines; excludes ImGui. */
object RenderStats {
    var drawCalls = 0
        private set
    var triangles = 0
        private set
    fun reset() { drawCalls = 0; triangles = 0 }
    fun record(indices: Int) { drawCalls++; triangles += indices / 3 }
}
