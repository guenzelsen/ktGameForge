package io.github.guenzelsen.ktGameForge.gui

import imgui.ImGui
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshData
import kotlin.math.min

/** Draws a compact isometric wireframe thumbnail from imported CPU geometry. */
object ModelPreview {
    private const val BASE_SIZE = 140f
    private const val BASE_PADDING = 12f
    private const val BASE_FONT_SIZE = 16f
    private const val MAX_TRIANGLES = 700
    private const val LINE_COLOR = -0x33889901

    fun draw(meshes: List<MeshData>) {
        val size = min(BASE_SIZE * ImGui.getFontSize() / BASE_FONT_SIZE, ImGui.getContentRegionAvailX())
        val padding = BASE_PADDING * ImGui.getFontSize() / BASE_FONT_SIZE
        val segments = ArrayList<Pair<Pair<Float, Float>, Pair<Float, Float>>>()
        for (mesh in meshes) {
            val positions = mesh.positions
            val indices = mesh.indices
            for (triangle in 0 until min(indices.size / 3, MAX_TRIANGLES)) {
                val points =
                    (0..2).map { vertex ->
                        val offset = indices[triangle * 3 + vertex] * 3
                        val x = positions[offset]
                        val y = positions[offset + 1]
                        val z = positions[offset + 2]
                        Pair(x - z * 0.55f, -y + (x + z) * 0.28f)
                    }
                for (edge in 0..2) segments.add(points[edge] to points[(edge + 1) % 3])
            }
        }
        val x = ImGui.getCursorScreenPosX()
        val y = ImGui.getCursorScreenPosY()
        ImGui.dummy(size, size)
        if (segments.isEmpty()) return
        val points = segments.flatMap { listOf(it.first, it.second) }
        val minX = points.minOf { it.first }
        val maxX = points.maxOf { it.first }
        val minY = points.minOf { it.second }
        val maxY = points.maxOf { it.second }
        val span = maxOf(maxX - minX, maxY - minY, 0.001f)
        val scale = (size - 2f * padding).coerceAtLeast(1f) / span
        val offsetX = x + (size - (maxX - minX) * scale) / 2f
        val offsetY = y + (size - (maxY - minY) * scale) / 2f
        val drawList = ImGui.getWindowDrawList()
        for ((a, b) in segments) {
            drawList.addLine(
                offsetX + (a.first - minX) * scale,
                offsetY + (a.second - minY) * scale,
                offsetX + (b.first - minX) * scale,
                offsetY + (b.second - minY) * scale,
                LINE_COLOR,
                1f,
            )
        }
    }
}
