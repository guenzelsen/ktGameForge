package com.kotlin.game.engine.core

import com.kotlin.game.engine.graphics.Camera
import com.kotlin.game.engine.graphics.MasterRenderer
import com.kotlin.game.engine.graphics.Texture
import com.kotlin.game.engine.gui.EditorUi
import com.kotlin.game.engine.gui.GuiSystem
import com.kotlin.game.engine.input.CameraController
import com.kotlin.game.engine.input.Input
import com.kotlin.game.engine.input.PlayerController
import com.kotlin.game.engine.scene.AssetManager
import com.kotlin.game.engine.scene.Scene
import com.kotlin.game.engine.scene.SceneFiles
import com.kotlin.game.engine.scene.ScenePersistence
import java.nio.file.Path

const val WINDOW_WIDTH = 1920
const val WINDOW_HEIGHT = 1080

fun main(args: Array<String>) {
    val window = Window("Kotlin Engine", WINDOW_WIDTH, WINDOW_HEIGHT)
    val gui = GuiSystem(window.handle)
    val input = Input(window.handle)
    val camera = Camera(WINDOW_WIDTH, WINDOW_HEIGHT)
    val renderer = MasterRenderer(window)
    val scene = Scene()
    val assets = AssetManager()
    val cameraController = CameraController(camera, input)
    val playerController = PlayerController(camera, input, scene)

    val smokeTest = "--smoke-test" in args || "--editor-smoke-test" in args
    if (smokeTest) imgui.ImGui.getIO().setIniFilename(null)
    var renderedFrames = 0
    var viewport: com.kotlin.game.engine.gui.EditorViewport? = null
    input.setCursorMode(false)
    try {
        window.onResize { width, height -> camera.updateProjection(width, height) }
        val scenePath = args.firstOrNull { it.startsWith("--scene=") }?.substringAfter('=')?.let { Path.of(it).toAbsolutePath().normalize() }
        val sceneFile = if (scenePath != null) SceneFiles.read(scenePath) else {
            val sample = checkNotNull(MainKtResource.sample()) { "Missing bundled sample scene" }
            SceneFiles.decode(sample)
        }
        ScenePersistence.apply(scene, sceneFile, assets)
        val editorUI = EditorUi(scene, assets, scenePath, playerController::resetSceneState)
        viewport = com.kotlin.game.engine.gui.EditorViewport(editorUI.session, input)
        val editorSmoke = if ("--editor-smoke-test" in args) EditorSmokeTest(editorUI.session, assets, viewport) else null
        Time.init()
        val fixedStepClock = FixedStepClock()
        while (!window.shouldClose()) {
            Time.update()
            window.updateTitleWithFPS()

            editorSmoke?.advance(renderedFrames)
            gui.update(Time.deltaTime) { editorSmoke?.queueInput(renderedFrames) }
            editorUI.render()
            viewport.render(renderer, camera, Time.deltaTime) {
                camera.position.set(viewport.camera.position)
                camera.rotation.set(viewport.camera.rotation)
                playerController.resetSceneState()
            }
            if (editorUI.session.mode == com.kotlin.game.engine.gui.EditorSession.Mode.PLAY) {
                cameraController.update(!input.isCursorLocked)
                playerController.handleInteraction(!input.isCursorLocked, !input.isCursorLocked)
                fixedStepClock.advance(Time.deltaTime.toDouble()) { step ->
                    playerController.update(step, !input.isCursorLocked)
                    scene.update(step)
                }
            } else if (editorUI.session.consumeStep()) {
                playerController.update(1f / 60f, true)
                scene.update(1f / 60f)
            }
            org.lwjgl.opengl.GL11.glViewport(0, 0, ImGuiSize.width(), ImGuiSize.height())
            org.lwjgl.opengl.GL11.glClear(org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT or org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT)

            gui.render()
            if (smokeTest) {
                check(org.lwjgl.opengl.GL11.glGetError() == org.lwjgl.opengl.GL11.GL_NO_ERROR) { "OpenGL error during smoke test" }
                if (renderedFrames == 59) args.firstOrNull { it.startsWith("--screenshot=") }?.let {
                    EditorSmokeTest.screenshot(Path.of(it.substringAfter('=')), ImGuiSize.width(), ImGuiSize.height())
                }
            }

            input.update()
            window.update()
            renderedFrames++
            if (smokeTest && renderedFrames >= 60) window.requestClose()
        }

    } finally {
        viewport?.close()
        input.cleanup()
        gui.cleanup()
        scene.cleanup()
        assets.close()
        renderer.cleanup()
        Texture.cleanup()
        window.cleanup()
    }
    if (smokeTest) {
        check(renderedFrames >= 60) { "Smoke test ended after only $renderedFrames frames" }
        println("Smoke test completed: rendered $renderedFrames frames and shut down cleanly")
    }
}

private object MainKtResource {
    fun sample(): String? = javaClass.getResourceAsStream("/scenes/sample.scene.json")?.bufferedReader()?.use { it.readText() }
}

private object ImGuiSize {
    fun width() = (imgui.ImGui.getIO().displaySizeX * imgui.ImGui.getIO().displayFramebufferScaleX).toInt()
    fun height() = (imgui.ImGui.getIO().displaySizeY * imgui.ImGui.getIO().displayFramebufferScaleY).toInt()
}
