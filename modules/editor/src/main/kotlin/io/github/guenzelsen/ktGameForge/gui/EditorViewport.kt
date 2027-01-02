package io.github.guenzelsen.ktGameForge.gui

import imgui.ImGui
import imgui.extension.imguizmo.ImGuizmo
import imgui.extension.imguizmo.flag.Mode
import imgui.extension.imguizmo.flag.Operation
import imgui.flag.ImGuiWindowFlags
import imgui.type.ImString
import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.graphics.port.GraphicsPort
import io.github.guenzelsen.ktGameForge.graphics.port.ViewportSurface
import io.github.guenzelsen.ktGameForge.input.api.InputState
import io.github.guenzelsen.ktGameForge.kernel.RunMode
import io.github.guenzelsen.ktGameForge.math.AABB
import io.github.guenzelsen.ktGameForge.math.Bounds
import io.github.guenzelsen.ktGameForge.math.Camera
import io.github.guenzelsen.ktGameForge.math.Ray
import io.github.guenzelsen.ktGameForge.math.Transform
import io.github.guenzelsen.ktGameForge.physics.api.PlayerBody
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.Light
import io.github.guenzelsen.ktGameForge.scene.SceneRenderView
import org.joml.Matrix4f
import org.joml.Vector2f
import org.joml.Vector3f
import org.joml.Vector4f
import org.lwjgl.glfw.GLFW.*
import java.nio.file.Path

/** Renders the scene into an editor panel and handles viewport input. */
class EditorViewport(
    private val session: EditorSession,
    private val input: InputState,
    private val graphics: GraphicsPort,
    private val assets: AssetManager,
    private val gui: GuiSystem,
) : AutoCloseable {
    val camera =
        Camera(INITIAL_WIDTH, INITIAL_HEIGHT).also {
            it.position.set(0f, INITIAL_CAMERA_HEIGHT, INITIAL_CAMERA_DISTANCE)
            it.rotation.x = INITIAL_CAMERA_PITCH
        }
    private val target: ViewportSurface = graphics.createViewport()
    private var operation = Operation.TRANSLATE
    var errorMessage: String? = null
    private var pendingEdit = false
    private var local = false
    private var snapping = false
    private val snap = floatArrayOf(1f)
    private var grid = true
    private var colliders = false
    private var rays = false
    private var lights = false
    private val shaderDirectory = ImString(ShaderSourceDirectory.default(), SHADER_DIRECTORY_CAPACITY)
    private var lastRay: Ray? = null
    private var x = 0f
    private var y = 0f
    private var width = 1f
    private var height = 1f
    private var viewProjection = Matrix4f()

    /** Renders the scene texture and handles viewport tools. */
    fun render(
        playerCamera: Camera,
        dt: Float,
        onPlay: () -> Unit,
    ) {
        ImGui.begin("Viewport", ImGuiWindowFlags.MenuBar)
        if (ImGui.beginMenuBar()) {
            if (ImGui.beginMenu("Overlays")) {
                if (ImGui.menuItem("Grid", "", grid)) grid = !grid
                if (ImGui.menuItem("Colliders", "", colliders)) colliders = !colliders
                if (ImGui.menuItem("Raycasts", "", rays)) rays = !rays
                if (ImGui.menuItem("Lights", "", lights)) lights = !lights
                ImGui.endMenu()
            }
            if (ImGui.beginMenu("View")) {
                if (ImGui.menuItem("Focus selected", "F")) focusSelection()
                ImGui.endMenu()
            }
            if (ImGui.beginMenu("Rendering")) {
                drawRenderingSettings()
                ImGui.endMenu()
            }
            ImGui.endMenuBar()
        }
        if (EditorControls.button("> Play", "Test the current scene")) {
            if (session.mode == RunMode.EDIT) onPlay()
            session.play()
        }
        ImGui.sameLine()
        if (EditorControls.button("|| Pause", "Pause or resume the running scene")) {
            session.pause()
            input.setCursorMode(false)
        }
        ImGui.sameLine()
        if (EditorControls.button(">| Step", "Advance one physics step while paused")) session.step()
        ImGui.sameLine()
        if (EditorControls.button("[] Stop", "Return to the editable scene")) {
            session.stop()
            input.setCursorMode(false)
        }
        ImGui.sameLine()
        ImGui.text(session.mode.name)
        // While a scene runs, F is a key of the game.
        val shortcuts = session.mode == RunMode.EDIT && ImGui.isWindowFocused() && !ImGui.getIO().wantTextInput
        if (shortcuts && input.isKeyJustPressed(GLFW_KEY_F)) focusSelection()
        if (ImGui.radioButton("Move", operation == Operation.TRANSLATE)) operation = Operation.TRANSLATE
        EditorControls.tooltip("Move selected objects")
        ImGui.sameLine()
        if (ImGui.radioButton("Rotate", operation == Operation.ROTATE)) operation = Operation.ROTATE
        EditorControls.tooltip("Rotate selected objects")
        ImGui.sameLine()
        if (ImGui.radioButton("Scale", operation == Operation.SCALE)) operation = Operation.SCALE
        EditorControls.tooltip("Scale selected objects")
        if (ImGui.checkbox("Local", local)) local = !local
        ImGui.sameLine()
        if (ImGui.checkbox("Snap", snapping)) snapping = !snapping
        ImGui.setNextItemWidth(SNAP_CONTROL_WIDTH * gui.uiScale)
        ImGui.sameLine()
        ImGui.dragFloat("Step##snap", snap, SNAP_DRAG_SPEED, MINIMUM_SNAP, MAXIMUM_SNAP)
        if (errorMessage != null) ImGui.textColored(1f, 0.46f, 0.42f, 1f, errorMessage)
        x = ImGui.getCursorScreenPosX()
        y = ImGui.getCursorScreenPosY()
        width = ImGui.getContentRegionAvailX().coerceAtLeast(MINIMUM_VIEWPORT_SIZE)
        height = ImGui.getContentRegionAvailY().coerceAtLeast(MINIMUM_VIEWPORT_SIZE)
        val activeCamera = if (session.mode == RunMode.EDIT) camera else playerCamera
        activeCamera.updateProjection(width.toInt(), height.toInt())
        val pixelWidth = (width * ImGui.getIO().displayFramebufferScaleX).toInt().coerceAtLeast(1)
        val pixelHeight = (height * ImGui.getIO().displayFramebufferScaleY).toInt().coerceAtLeast(1)
        target.bind(pixelWidth, pixelHeight)
        graphics.resetStats()
        graphics.render(SceneRenderView.of(session.scene, assets::skybox), activeCamera)
        if (session.mode == RunMode.EDIT && graphics.capabilities.selectionOutline) {
            session.selected?.let { graphics.outline(SceneRenderView.subtree(it), activeCamera) }
        }
        target.unbind()
        gui.image(target, width, height)
        val hovered = ImGui.isItemHovered()
        if (input.isKeyJustPressed(GLFW_KEY_ESCAPE)) input.setCursorMode(false)
        if (session.mode == RunMode.EDIT) {
            if (input.isCursorLocked) input.setCursorMode(false)
            val flying = hovered && ImGui.isMouseDown(GLFW_MOUSE_BUTTON_RIGHT) && !ImGui.getIO().wantTextInput
            input.updateMouse(camera, flying)
            if (flying) {
                val distance = dt * EDITOR_CAMERA_SPEED
                if (input.isKeyPressed(GLFW_KEY_W)) camera.position.add(camera.getForward().mul(distance))
                if (input.isKeyPressed(GLFW_KEY_S)) camera.position.sub(camera.getForward().mul(distance))
                if (input.isKeyPressed(GLFW_KEY_A)) camera.position.sub(camera.getRight().mul(distance))
                if (input.isKeyPressed(GLFW_KEY_D)) camera.position.add(camera.getRight().mul(distance))
                if (input.isKeyPressed(GLFW_KEY_Q)) camera.position.y -= distance
                if (input.isKeyPressed(GLFW_KEY_E)) camera.position.y += distance
            }
        } else if (hovered && ImGui.isMouseClicked(GLFW_MOUSE_BUTTON_LEFT) && session.mode == RunMode.PLAY) {
            input.setCursorMode(true)
        }
        val view = activeCamera.getViewMatrix().get(FloatArray(16))
        val projection = activeCamera.getProjectionMatrix().get(FloatArray(16))
        viewProjection = Matrix4f(activeCamera.getProjectionMatrix()).mul(activeCamera.getViewMatrix())
        ImGui.getWindowDrawList().pushClipRect(x, y, x + width, y + height, true)
        ImGuizmo.setDrawList()
        ImGuizmo.setRect(x, y, width, height)
        ImGuizmo.setOrthographic(false)
        if (grid) ImGuizmo.drawGrid(view, projection, Matrix4f().get(FloatArray(16)), 50f)
        if (colliders) session.objects().forEach { it.colliderBounds()?.let { box -> drawBox(box, 0xff55dd55.toInt()) } }
        if (session.mode != RunMode.EDIT) drawPlayerOverlay()
        if (lights) {
            for (obj in session.objects().filter { it.component<Light>() != null }) {
                val light = obj.transform.getWorldMatrix().getTranslation(Vector3f())
                for (axis in 0..2) {
                    line(
                        Vector3f(light).apply { setComponent(axis, get(axis) - 0.6f) },
                        Vector3f(light).apply {
                            setComponent(
                                axis,
                                get(axis) + 0.6f,
                            )
                        },
                        0xff55ffff.toInt(),
                    )
                }
            }
        }
        if (rays) lastRay?.let { line(it.origin, Vector3f(it.origin).add(Vector3f(it.direction).mul(100f)), 0xffee66ff.toInt()) }
        if (session.mode == RunMode.EDIT) {
            if (hovered && input.isKeyJustPressed(GLFW_KEY_DELETE) && !ImGui.getIO().wantTextInput) session.delete()
            session.selected?.let { obj ->
                val roots = session.rootsOfSelection()
                val grouped = roots.size > 1
                val matrix = if (grouped) Matrix4f().translation(groupPivot(roots)) else obj.transform.getWorldMatrix()
                val before = Matrix4f(matrix)
                val values = matrix.get(FloatArray(16))
                if (snapping) {
                    ImGuizmo.manipulate(
                        view,
                        projection,
                        operation,
                        if (local && !grouped) Mode.LOCAL else Mode.WORLD,
                        values,
                        FloatArray(16),
                        FloatArray(3) { snap[0].coerceAtLeast(MINIMUM_SNAP) },
                    )
                } else {
                    ImGuizmo.manipulate(view, projection, operation, if (local && !grouped) Mode.LOCAL else Mode.WORLD, values)
                }
                if (ImGuizmo.isUsing()) {
                    try {
                        if (grouped) {
                            session.transformGroup(before, Matrix4f().set(values))
                        } else {
                            val parent = obj.transform.parent?.getWorldMatrix() ?: Matrix4f()
                            if (kotlin.math.abs(parent.determinant()) > 1e-6f) {
                                applyLocalMatrix(obj.transform, parent.invert().mul(Matrix4f().set(values)))
                            }
                        }
                        pendingEdit = true
                        errorMessage = null
                    } catch (error: IllegalArgumentException) {
                        errorMessage = error.message
                    }
                }
            }
            if (hovered && ImGui.isMouseClicked(GLFW_MOUSE_BUTTON_LEFT) && !ImGuizmo.isOver() && !ImGuizmo.isUsing()) {
                val nx = (ImGui.getMousePosX() - x) / width * 2f - 1f
                val ny = 1f - (ImGui.getMousePosY() - y) / height * 2f
                val inverse = Matrix4f(viewProjection).invert()
                val near = inverse.transformProject(Vector3f(nx, ny, -1f))
                val far = inverse.transformProject(Vector3f(nx, ny, 1f))
                val ray = Ray(near, far.sub(near).normalize())
                lastRay = ray
                val hit =
                    session
                        .objects()
                        .mapNotNull { obj ->
                            obj.mesh?.let {
                                Bounds.transform(AABB(it.min, it.max), obj.transform.getWorldMatrix()).intersectRay(ray)?.let { distance ->
                                    obj to
                                        distance
                                }
                            }
                        }.minByOrNull { it.second }
                        ?.first
                session.selectFromViewport(hit, ImGui.getIO().keyCtrl)
            }
        }
        ImGui.getWindowDrawList().popClipRect()
        ImGui.end()
        ImGui.begin("Diagnostics")
        ImGui.text("Frame %.2f ms | Physics %.3f ms".format(dt * MILLISECONDS_PER_SECOND, session.scene.stats.stepMilliseconds))
        ImGui.text("Draws %d | Triangles %d | Culled %d".format(graphics.drawCalls, graphics.triangles, graphics.culledObjects))
        ImGui.textWrapped("Edit: hold RMB + WASD, Q/E down/up. Play: click view to capture, Esc releases.")
        ImGui.end()
        if (pendingEdit && !ImGui.isAnyItemActive() && !ImGuizmo.isUsing()) {
            session.commit()
            pendingEdit = false
        }
    }

    private fun drawRenderingSettings() {
        ImGui.beginDisabled(session.mode != RunMode.EDIT)
        var settings = session.scene.settings
        val spawn = settings.spawn.toFloatArray()
        if (ImGui.dragFloat3("Player spawn", spawn, 0.1f)) settings = settings.copy(spawn = spawn.toList())
        var player = settings.player
        if (ImGui.collapsingHeader("Player body and movement")) {
            player =
                player.copy(
                    radius = ComponentInspector.number("Radius", player.radius, 0.05f, 2f),
                    height = ComponentInspector.number("Height", player.height, 0.5f, 4f),
                    eyeHeight = ComponentInspector.number("Eye height", player.eyeHeight, 0f, player.height),
                    walkSpeed = ComponentInspector.number("Walk speed", player.walkSpeed, 0f, 30f),
                    jumpSpeed = ComponentInspector.number("Jump speed", player.jumpSpeed, 0f, 30f),
                    slopeLimitDegrees = ComponentInspector.number("Slope limit (degrees)", player.slopeLimitDegrees, 0f, 89f),
                    stepHeight = ComponentInspector.number("Step height", player.stepHeight, 0f, 2f),
                    snapDistance = ComponentInspector.number("Ground snap", player.snapDistance, 0f, 2f),
                    coyoteSeconds = ComponentInspector.number("Coyote time (s)", player.coyoteSeconds, 0f, 1f),
                    pushSpeed = ComponentInspector.number("Crate push speed", player.pushSpeed, 0f, 30f),
                )
            player = player.copy(eyeHeight = player.eyeHeight.coerceAtMost(player.height))
            settings = settings.copy(player = player)
        }
        if (graphics.capabilities.shadows) {
            if (ImGui.checkbox("Shadows", settings.shadows)) settings = settings.copy(shadows = !settings.shadows)
            if (ImGui.beginCombo("Shadow quality", settings.shadowResolution.toString())) {
                for (size in shadowResolutions) if (ImGui.selectable(size.toString())) settings = settings.copy(shadowResolution = size)
                ImGui.endCombo()
            }
            settings =
                settings.copy(
                    shadowBias = ComponentInspector.number("Bias", settings.shadowBias, 0f, 0.05f),
                    shadowExtent = ComponentInspector.number("Shadow coverage", settings.shadowExtent, 1f, 100f),
                )
        } else {
            ImGui.textDisabled("Shadows unavailable on this graphics backend")
        }
        if (graphics.capabilities.fog) {
            if (ImGui.checkbox("Distance fog", settings.fogEnabled)) settings = settings.copy(fogEnabled = !settings.fogEnabled)
            if (settings.fogEnabled) {
                val fog = settings.fogColor.toFloatArray()
                if (ImGui.colorEdit3("Fog colour", fog)) settings = settings.copy(fogColor = fog.toList())
                val start = ComponentInspector.number("Fog start", settings.fogStart, 0f, 500f)
                val end = ComponentInspector.number("Fog end", settings.fogEnd, 1f, 1000f)
                settings = settings.copy(fogStart = start, fogEnd = maxOf(end, start + 1f))
            }
        } else {
            ImGui.textDisabled("Fog unavailable on this graphics backend")
        }
        if (settings != session.scene.settings) pendingEdit = true
        session.scene.settings = settings
        ImGui.endDisabled()
        if (graphics.capabilities.shaderReload) {
            ImGui.inputText("Shader directory", shaderDirectory)
            if (ImGui.button("Reload shaders")) graphics.reloadShaders(Path.of(shaderDirectory.get()))
        } else {
            ImGui.textDisabled("Shader reload unavailable on this graphics backend")
        }
        graphics.shaderError?.let { ImGui.textWrapped(it) }
        if (graphics.capabilities.frustumCulling) {
            if (ImGui.checkbox("Frustum culling", graphics.culling)) graphics.culling = !graphics.culling
        } else {
            ImGui.textDisabled("Frustum culling unavailable on this graphics backend")
        }
    }

    private fun groupPivot(objects: List<GameObject>): Vector3f {
        val center = Vector3f()
        objects.forEach { center.add(it.transform.getWorldMatrix().getTranslation(Vector3f())) }
        return center.div(objects.size.toFloat())
    }

    /** Moves the editor camera to frame the selected group. */
    fun focusSelection() {
        val objects = session.rootsOfSelection()
        if (objects.isEmpty()) return
        val center = groupPivot(objects)
        val radius =
            objects.mapNotNull { it.getAABB() }.maxOfOrNull { box ->
                maxOf(Vector3f(box.min).distance(center), Vector3f(box.max).distance(center))
            } ?: 1f
        camera.position.set(center).sub(camera.getForward().mul((radius * 2.5f).coerceAtLeast(3f)))
    }

    /** Projects a world-space point into viewport coordinates. */
    fun screenPosition(point: Vector3f): Vector2f? {
        val clip = viewProjection.transform(Vector4f(point, 1f))
        if (clip.w <= 0f) return null
        return Vector2f(x + (clip.x / clip.w + 1f) * width / 2f, y + (1f - clip.y / clip.w) * height / 2f)
    }

    private fun line(
        a: Vector3f,
        b: Vector3f,
        color: Int,
    ) {
        val pa = viewProjection.transform(Vector4f(a, 1f))
        val pb = viewProjection.transform(Vector4f(b, 1f))
        if (pa.w <= 0f || pb.w <= 0f) return
        ImGui.getWindowDrawList().addLine(
            x + (pa.x / pa.w + 1f) * width / 2f,
            y + (1f - pa.y / pa.w) * height / 2f,
            x + (pb.x / pb.w + 1f) * width / 2f,
            y + (1f - pb.y / pb.w) * height / 2f,
            color,
            1.5f,
        )
    }

    /** Shows the player's capsule, its ground normal, and the step probe ahead of its walk direction. */
    private fun drawPlayerOverlay() {
        val scene = session.scene
        val player = scene.settings.player
        val body = scene.services.find<PlayerBody>() ?: return
        val feet = Vector3f(body.position).sub(0f, player.eyeHeight, 0f)
        drawCapsule(
            Vector3f(feet).add(0f, player.radius, 0f),
            Vector3f(feet).add(0f, player.height - player.radius, 0f),
            player.radius,
            PLAYER_BODY_COLOR,
        )
        if (body.grounded) {
            line(feet, Vector3f(feet).add(Vector3f(body.groundNormal).mul(NORMAL_LENGTH)), GROUND_NORMAL_COLOR)
        }
        val walk = Vector3f(body.intent.walk).also { it.y = 0f }
        if (walk.lengthSquared() > 0f) {
            walk.normalize()
            val front = Vector3f(feet).add(Vector3f(walk).mul(player.radius))
            line(front, Vector3f(front).add(0f, player.stepHeight, 0f), STEP_PROBE_COLOR)
        }
    }

    /** Draws a vertical capsule as two rings at the sphere centres plus four connecting edges. */
    private fun drawCapsule(
        bottomCenter: Vector3f,
        topCenter: Vector3f,
        radius: Float,
        color: Int,
    ) {
        fun ringPoint(
            center: Vector3f,
            index: Int,
        ): Vector3f {
            val angle = 2.0 * Math.PI * index / CAPSULE_SEGMENTS
            return Vector3f(center).add((kotlin.math.cos(angle) * radius).toFloat(), 0f, (kotlin.math.sin(angle) * radius).toFloat())
        }
        for (center in listOf(bottomCenter, topCenter)) {
            for (index in 0 until CAPSULE_SEGMENTS) line(ringPoint(center, index), ringPoint(center, index + 1), color)
        }
        for (index in 0 until CAPSULE_EDGES) {
            val quarter = index * CAPSULE_SEGMENTS / CAPSULE_EDGES
            line(ringPoint(bottomCenter, quarter), ringPoint(topCenter, quarter), color)
        }
    }

    private fun drawBox(
        box: AABB,
        color: Int,
    ) {
        val corners =
            (0..7).map { i ->
                Vector3f(
                    if (i and 1 ==
                        0
                    ) {
                        box.min.x
                    } else {
                        box.max.x
                    },
                    if (i and 2 == 0) box.min.y else box.max.y,
                    if (i and 4 == 0) box.min.z else box.max.z,
                )
            }
        for (i in 0..7) for (bit in listOf(1, 2, 4)) if (i and bit == 0) line(corners[i], corners[i or bit], color)
    }

    override fun close() = target.close()

    companion object {
        private const val PLAYER_BODY_COLOR = 0xffddd055.toInt()
        private const val CAPSULE_SEGMENTS = 16
        private const val CAPSULE_EDGES = 4
        private const val GROUND_NORMAL_COLOR = 0xff55aaff.toInt()
        private const val STEP_PROBE_COLOR = 0xffff7755.toInt()
        private const val NORMAL_LENGTH = 0.6f
        private const val INITIAL_WIDTH = 1280
        private const val INITIAL_HEIGHT = 720
        private const val INITIAL_CAMERA_HEIGHT = 5f
        private const val INITIAL_CAMERA_DISTANCE = 12f
        private const val INITIAL_CAMERA_PITCH = 15f
        private const val EDITOR_CAMERA_SPEED = 10f
        private const val SHADER_DIRECTORY_CAPACITY = 512
        private const val MINIMUM_VIEWPORT_SIZE = 1f
        private const val MILLISECONDS_PER_SECOND = 1000f
        private const val SNAP_CONTROL_WIDTH = 90f
        private const val SNAP_DRAG_SPEED = 0.1f
        private const val MINIMUM_SNAP = 0.01f
        private const val MAXIMUM_SNAP = 90f
        private val shadowResolutions = listOf(512, 1024, 2048, 4096)

        /** Decompose in the same XYZ rotation order as Transform. */
        fun applyLocalMatrix(
            transform: Transform,
            matrix: Matrix4f,
        ) {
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
