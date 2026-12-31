package io.github.guenzelsen.ktGameForge.diagnostics

import imgui.ImGui
import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.gui.EditorSession
import io.github.guenzelsen.ktGameForge.gui.EditorViewport
import io.github.guenzelsen.ktGameForge.kernel.RunMode
import io.github.guenzelsen.ktGameForge.persistence.ScenePersistence
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.ComponentTypes
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.GeometryFile
import io.github.guenzelsen.ktGameForge.scene.GeometryTypes
import io.github.guenzelsen.ktGameForge.scene.RigidBody
import io.github.guenzelsen.ktGameForge.scene.SceneFile
import org.joml.Vector3f
import java.nio.file.Files

/** Optional desktop integration check, invoked with --editor-smoke-test. */
class EditorSmokeTest(
    private val editor: EditorSession,
    private val assets: AssetManager,
    private val viewport: EditorViewport,
) {
    private val original = ScenePersistence.capture(editor.scene)
    private var editable: SceneFile? = null

    /** Processes elapsed time in fixed simulation steps. */
    fun advance(frame: Int) {
        when (frame) {
            1 -> {
                editor.create(GameObject(assets.cube(), name = "Smoke cube").also { it.geometryRef = GeometryFile(GeometryTypes.CUBE) })
                editor.edit {
                    editor.selected!!
                        .transform.position
                        .set(0f, 2f, 0f)
                    editor.selected!!.components.add(RigidBody(ComponentFile(type = ComponentTypes.RIGID_BODY)))
                }
                editor.duplicate()
                editor.delete()
                editor.undo()
                editor.redo()
                check(editor.objects().count { it.name == "Smoke cube" } == 1)
                editor.create(assets.modelObject("models/cactus_tall.obj"))
                editor.undo()
                editable = ScenePersistence.capture(editor.scene)
                val file = Files.createTempFile("editor-smoke-", ".scene.json")
                try {
                    SceneFiles.write(file, editable!!)
                    check(SceneFiles.read(file) == editable)
                } finally {
                    Files.deleteIfExists(file)
                }
                editor.selectedId = editor.objects().first { it.name == "Smoke cube" }.id
            }
            10 -> editor.play()
            20 -> {
                editor.pause()
                editor.step()
            }
            22 -> check(!editor.stepRequested)
            30 -> {
                editor.stop()
                check(ScenePersistence.capture(editor.scene) == editable)
                editor.undo()
                editor.redo()
                check(ScenePersistence.capture(editor.scene) == editable)
            }
            40 -> editor.selectedId = null
            45 -> check(editor.selected?.name == "Cactus") { "Viewport click did not select the whole cactus model" }
            59 -> {
                check(editor.mode == RunMode.EDIT)
                check(ScenePersistence.capture(editor.scene) == editable) { "Selection changed the scene" }
                check(original != ScenePersistence.capture(editor.scene))
                println(
                    "Editor smoke check passed: create, duplicate, delete, import, undo/redo, save round trip, Play/Pause/Step/Stop, viewport selection",
                )
            }
        }
    }

    /** Queues scripted input for an editor smoke-test frame. */
    fun queueInput(frame: Int) {
        if (frame < 40) return
        val box = editor.objects().first { it.name == "Cactus mesh" }.getAABB()!!
        val center = Vector3f(box.min).add(box.max).mul(0.5f)
        val position = checkNotNull(viewport.screenPosition(center))
        ImGui.getIO().addMousePosEvent(position.x, position.y)
        if (frame == 41) ImGui.getIO().addMouseButtonEvent(0, true)
        if (frame == 42) ImGui.getIO().addMouseButtonEvent(0, false)
    }
}
