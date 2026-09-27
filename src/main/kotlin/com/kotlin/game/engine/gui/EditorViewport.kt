package com.kotlin.game.engine.gui

import com.kotlin.game.engine.graphics.*
import com.kotlin.game.engine.input.Input
import com.kotlin.game.engine.math.Transform
import com.kotlin.game.engine.physics.*
import imgui.ImGui
import imgui.extension.imguizmo.ImGuizmo
import imgui.extension.imguizmo.flag.Mode
import imgui.extension.imguizmo.flag.Operation
import org.joml.Matrix4f
import org.joml.Vector2f
import org.joml.Vector3f
import org.joml.Vector4f
import org.lwjgl.glfw.GLFW.*

class EditorViewport(private val session: EditorSession, private val input: Input) : AutoCloseable {
    val camera = Camera(1280, 720).also { it.position.set(0f, 5f, 12f); it.rotation.x = 15f }
    private val target = ViewportTarget()
    private var operation = Operation.TRANSLATE
    private var local = false
    private var snapping = false
    private val snap = floatArrayOf(1f)
    private var grid = true
    private var colliders = false
    private var rays = false
    private var lights = false
    private var lastRay: Ray? = null
    private var x = 0f
    private var y = 0f
    private var width = 1f
    private var height = 1f
    private var viewProjection = Matrix4f()

    fun render(renderer: MasterRenderer, playerCamera: Camera, dt: Float, onPlay: () -> Unit) {
        ImGui.begin("Viewport")
        if (ImGui.button("Play")) { if (session.mode == EditorSession.Mode.EDIT) onPlay(); session.play() }
        ImGui.sameLine()
        if (ImGui.button("Pause")) { session.pause(); input.setCursorMode(false) }
        ImGui.sameLine()
        if (ImGui.button("Step")) session.step()
        ImGui.sameLine()
        if (ImGui.button("Stop")) { session.stop(); input.setCursorMode(false) }
        ImGui.sameLine(); ImGui.text(session.mode.name)
        if (ImGui.radioButton("Move", operation == Operation.TRANSLATE)) operation = Operation.TRANSLATE
        ImGui.sameLine()
        if (ImGui.radioButton("Rotate", operation == Operation.ROTATE)) operation = Operation.ROTATE
        ImGui.sameLine()
        if (ImGui.radioButton("Scale", operation == Operation.SCALE)) operation = Operation.SCALE
        ImGui.sameLine()
        if (ImGui.checkbox("Local", local)) local = !local
        ImGui.sameLine()
        if (ImGui.checkbox("Snap", snapping)) snapping = !snapping
        ImGui.setNextItemWidth(90f); ImGui.sameLine(); ImGui.dragFloat("Step##snap", snap, 0.1f, 0.01f, 90f)
        if (ImGui.checkbox("Grid", grid)) grid = !grid
        ImGui.sameLine(); if (ImGui.checkbox("Colliders", colliders)) colliders = !colliders
        ImGui.sameLine(); if (ImGui.checkbox("Raycasts", rays)) rays = !rays
        ImGui.sameLine(); if (ImGui.checkbox("Light", lights)) lights = !lights
        ImGui.textWrapped("Edit: hold RMB + WASD, Q/E down/up. Play: click view to capture, Esc releases.")
        x = ImGui.getCursorScreenPosX(); y = ImGui.getCursorScreenPosY()
        width = ImGui.getContentRegionAvailX().coerceAtLeast(1f)
        height = ImGui.getContentRegionAvailY().coerceAtLeast(1f)
        val activeCamera = if (session.mode == EditorSession.Mode.EDIT) camera else playerCamera
        activeCamera.updateProjection(width.toInt(), height.toInt())
        target.bind(width.toInt(), height.toInt())
        renderer.render(session.scene, activeCamera)
        if (session.mode == EditorSession.Mode.EDIT) session.selected?.let { renderer.outline(it, activeCamera) }
        target.unbind()
        ImGui.image(target.texture.toLong(), width, height, 0f, 1f, 1f, 0f)
        val hovered = ImGui.isItemHovered()
        if (input.isKeyJustPressed(GLFW_KEY_ESCAPE)) input.setCursorMode(false)
        if (session.mode == EditorSession.Mode.EDIT) {
            if (input.isCursorLocked) input.setCursorMode(false)
            val flying = hovered && ImGui.isMouseDown(1) && !ImGui.getIO().wantTextInput
            input.updateMouse(camera, flying)
            if (flying) {
                val distance = dt * 10f
                if (input.isKeyPressed(GLFW_KEY_W)) camera.position.add(camera.getForward().mul(distance))
                if (input.isKeyPressed(GLFW_KEY_S)) camera.position.sub(camera.getForward().mul(distance))
                if (input.isKeyPressed(GLFW_KEY_A)) camera.position.sub(camera.getRight().mul(distance))
                if (input.isKeyPressed(GLFW_KEY_D)) camera.position.add(camera.getRight().mul(distance))
                if (input.isKeyPressed(GLFW_KEY_Q)) camera.position.y -= distance
                if (input.isKeyPressed(GLFW_KEY_E)) camera.position.y += distance
            }
        } else if (hovered && ImGui.isMouseClicked(0) && session.mode == EditorSession.Mode.PLAY) input.setCursorMode(true)
        val view = activeCamera.getViewMatrix().get(FloatArray(16))
        val projection = activeCamera.getProjectionMatrix().get(FloatArray(16))
        viewProjection = Matrix4f(activeCamera.getProjectionMatrix()).mul(activeCamera.getViewMatrix())
        ImGui.getWindowDrawList().pushClipRect(x, y, x + width, y + height, true)
        ImGuizmo.setDrawList(); ImGuizmo.setRect(x, y, width, height); ImGuizmo.setOrthographic(false)
        if (grid) ImGuizmo.drawGrid(view, projection, Matrix4f().get(FloatArray(16)), 50f)
        if (colliders) session.objects().forEach { it.getAABB()?.let { box -> drawBox(box, 0xff55dd55.toInt()) } }
        if (lights) {
            val light = Vector3f(10f, 20f, 2f)
            for (axis in 0..2) line(Vector3f(light).apply { setComponent(axis, get(axis) - 0.6f) }, Vector3f(light).apply { setComponent(axis, get(axis) + 0.6f) }, 0xff55ffff.toInt())
        }
        if (rays) lastRay?.let { line(it.origin, Vector3f(it.origin).add(Vector3f(it.direction).mul(100f)), 0xffee66ff.toInt()) }
        if (session.mode == EditorSession.Mode.EDIT) {
            session.selected?.let { obj ->
                val matrix = obj.transform.getWorldMatrix().get(FloatArray(16))
                if (snapping) ImGuizmo.manipulate(view, projection, operation, if (local) Mode.LOCAL else Mode.WORLD, matrix, FloatArray(16), FloatArray(3) { snap[0].coerceAtLeast(0.01f) })
                else ImGuizmo.manipulate(view, projection, operation, if (local) Mode.LOCAL else Mode.WORLD, matrix)
                if (ImGuizmo.isUsing()) {
                    val parent = obj.transform.parent?.getWorldMatrix() ?: Matrix4f()
                    if (kotlin.math.abs(parent.determinant()) > 1e-6f) {
                        applyLocalMatrix(obj.transform, parent.invert().mul(Matrix4f().set(matrix)))
                    }
                }
            }
            if (hovered && ImGui.isMouseClicked(0) && !ImGuizmo.isOver() && !ImGuizmo.isUsing()) {
                val nx = (ImGui.getMousePosX() - x) / width * 2f - 1f
                val ny = 1f - (ImGui.getMousePosY() - y) / height * 2f
                val inverse = Matrix4f(viewProjection).invert()
                val near = inverse.transformProject(Vector3f(nx, ny, -1f))
                val far = inverse.transformProject(Vector3f(nx, ny, 1f))
                val ray = Ray(near, far.sub(near).normalize())
                lastRay = ray
                val hit = session.objects().mapNotNull { obj ->
                    obj.mesh?.let { Bounds.transform(AABB(it.min, it.max), obj.transform.getWorldMatrix()).intersectRay(ray)?.let { distance -> obj to distance } }
                }.minByOrNull { it.second }?.first
                session.selectFromViewport(hit)
            }
        }
        ImGui.getWindowDrawList().popClipRect()
        ImGui.end()
        if (!ImGui.isAnyItemActive() && !ImGuizmo.isUsing()) session.commit()
    }

    fun screenPosition(point: Vector3f): Vector2f? {
        val clip = viewProjection.transform(Vector4f(point, 1f))
        if (clip.w <= 0f) return null
        return Vector2f(x + (clip.x / clip.w + 1f) * width / 2f, y + (1f - clip.y / clip.w) * height / 2f)
    }

    private fun line(a: Vector3f, b: Vector3f, color: Int) {
        val pa = viewProjection.transform(Vector4f(a, 1f))
        val pb = viewProjection.transform(Vector4f(b, 1f))
        if (pa.w <= 0f || pb.w <= 0f) return
        ImGui.getWindowDrawList().addLine(x + (pa.x / pa.w + 1f) * width / 2f, y + (1f - pa.y / pa.w) * height / 2f,
            x + (pb.x / pb.w + 1f) * width / 2f, y + (1f - pb.y / pb.w) * height / 2f, color, 1.5f)
    }
    private fun drawBox(box: AABB, color: Int) {
        val corners = (0..7).map { i -> Vector3f(if (i and 1 == 0) box.min.x else box.max.x, if (i and 2 == 0) box.min.y else box.max.y, if (i and 4 == 0) box.min.z else box.max.z) }
        for (i in 0..7) for (bit in listOf(1, 2, 4)) if (i and bit == 0) line(corners[i], corners[i or bit], color)
    }
    override fun close() = target.close()

    companion object {
        /** Decompose in the same XYZ rotation order as Transform. */
        fun applyLocalMatrix(transform: Transform, matrix: Matrix4f) {
            val scale = matrix.getScale(Vector3f())
            if (scale.minComponent().let { scale[it] } < 1e-5f) return
            if (matrix.determinant() < 0f) scale.x = -scale.x
            val rotation = Matrix4f(matrix).scale(1f / scale.x, 1f / scale.y, 1f / scale.z).getEulerAnglesXYZ(Vector3f())
            transform.position.set(matrix.getTranslation(Vector3f()))
            transform.scale.set(scale)
            transform.rotation.set(rotation.mul((180.0 / Math.PI).toFloat()))
        }
    }
}
