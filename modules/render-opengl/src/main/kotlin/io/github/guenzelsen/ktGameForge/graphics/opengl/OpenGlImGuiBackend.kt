package io.github.guenzelsen.ktGameForge.graphics.opengl

import imgui.ImGui
import imgui.gl3.ImGuiImplGl3
import imgui.glfw.ImGuiImplGlfw
import io.github.guenzelsen.ktGameForge.graphics.port.GuiBackend
import io.github.guenzelsen.ktGameForge.graphics.port.ViewportSurface
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureResource

/** GLFW and OpenGL ImGui implementation for the current desktop backend. */
class OpenGlImGuiBackend(
    private val windowHandle: Long,
) : GuiBackend {
    private val implGlfw = ImGuiImplGlfw()
    private val implGl3 = ImGuiImplGl3()

    override fun initialize() {
        implGlfw.init(windowHandle, true)
        implGl3.init(GLSL_VERSION)
    }

    override fun beginFrame() {
        implGl3.newFrame()
        implGlfw.newFrame()
    }

    override fun render() = implGl3.renderDrawData(ImGui.getDrawData())

    override fun image(
        surface: ViewportSurface,
        width: Float,
        height: Float,
    ) {
        val target = surface as? OpenGlViewportSurface ?: error("Viewport belongs to a different graphics backend")
        ImGui.image(target.textureId.toLong(), width, height, 0f, 1f, 1f, 0f)
    }

    override fun image(
        texture: TextureResource,
        width: Float,
        height: Float,
    ) {
        val image = texture as? Texture ?: error("Texture belongs to a different graphics backend")
        ImGui.image(image.id.toLong(), width, height)
    }

    override fun close() {
        implGl3.shutdown()
        implGlfw.shutdown()
    }

    private companion object {
        const val GLSL_VERSION = "#version 330"
    }
}
