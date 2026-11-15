package com.kotlin.game.engine.core.port

import com.kotlin.game.engine.graphics.Camera
import com.kotlin.game.engine.scene.GameObject
import com.kotlin.game.engine.scene.Scene
import java.nio.file.Path

/** Rendering operations used by the application and editor, independent of a graphics API. */
interface GraphicsPort : GraphicsResourceFactory, AutoCloseable {
    /** Reports supported rendering controls and scene effects. */
    val capabilities: GraphicsCapabilities
    var culling: Boolean
    val culledObjects: Int
    val shaderError: String?
    val drawCalls: Int
    val triangles: Int
    /** Reloadable scene shader sources of this backend. */
    val sceneShaderSources: ShaderSourcePaths
    /** GPU time of the most recently completed scene render, or null when the backend cannot measure it yet. */
    val gpuMilliseconds: Double?

    /** Clears the window framebuffer before UI and scene drawing. */
    fun beginFrame(width: Int, height: Int)

    /** Clears accumulated scene draw statistics. */
    fun resetStats()

    /** Draws a scene with the supplied camera. */
    fun render(scene: Scene, camera: Camera)

    /** Draws an editor selection outline. */
    fun outline(obj: GameObject, camera: Camera)

    /** Creates an offscreen target for the editor viewport. */
    fun createViewport(): ViewportSurface

    /** Reloads the backend's scene shaders, [sceneShaderSources], from a directory. */
    fun reloadShaders(directory: Path): Boolean

    /** Replaces shader sources for a diagnostic or live editing session. */
    fun reloadShaderSources(vertex: Result<String>, fragment: Result<String>): Boolean

    /** Reports a pending graphics error for integration checks. */
    fun checkError()

    /** Describes the active graphics device for diagnostics. */
    fun deviceDescription(): String

    /** Saves the current framebuffer to a PNG file. */
    fun screenshot(path: Path, width: Int, height: Int)
}
