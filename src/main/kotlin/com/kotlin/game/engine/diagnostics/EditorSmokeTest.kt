package com.kotlin.game.engine.diagnostics

import com.kotlin.game.engine.assets.AssetManager
import com.kotlin.game.engine.document.SceneFiles
import com.kotlin.game.engine.gui.EditorSession
import com.kotlin.game.engine.gui.EditorViewport
import com.kotlin.game.engine.kernel.RunMode
import com.kotlin.game.engine.persistence.ScenePersistence
import com.kotlin.game.engine.scene.ComponentFile
import com.kotlin.game.engine.scene.ComponentTypes
import com.kotlin.game.engine.scene.GameObject
import com.kotlin.game.engine.scene.GeometryFile
import com.kotlin.game.engine.scene.GeometryTypes
import com.kotlin.game.engine.scene.RigidBody
import com.kotlin.game.engine.scene.SceneFile
import imgui.ImGui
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
