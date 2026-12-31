package io.github.guenzelsen.ktGameForge.gui

import imgui.ImGui
import imgui.type.ImInt
import imgui.type.ImString
import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.assets.ProjectFiles
import io.github.guenzelsen.ktGameForge.graphics.resource.AlphaMode
import io.github.guenzelsen.ktGameForge.scene.BehaviorSetting
import io.github.guenzelsen.ktGameForge.scene.BehaviorTypes
import io.github.guenzelsen.ktGameForge.scene.BodyTypes
import io.github.guenzelsen.ktGameForge.scene.ColliderShapes
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.ComponentTypes
import io.github.guenzelsen.ktGameForge.scene.Components
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.LightKinds
import io.github.guenzelsen.ktGameForge.scene.Scene
import io.github.guenzelsen.ktGameForge.scene.SettingType

/** Draws controls for the selected object’s components. */
class ComponentInspector(
    private val assets: AssetManager,
) {
    private val bundledTextures =
        javaClass
            .getResourceAsStream("/assets.txt")
            ?.bufferedReader()
            ?.use { it.readLines() }
            .orEmpty()
            .filter { it.endsWith(".png", true) || it.endsWith(".jpg", true) }
    private val textures get() =
        bundledTextures +
            (
                assets.project
                    ?.assets
                    .orEmpty()
                    .filter { it.type == ProjectFiles.TEXTURE }
                    .map { "asset:${it.id}" }
            )

    private val sounds = SoundChoices(assets)

    /** Keyframe editor state; its preview is cleared through [AnimationInspector.restore]. */
    val animation = AnimationInspector()
    var error: String? = null

    /** Draws editable controls for an object’s components. */
    fun render(
        obj: GameObject,
        scene: Scene,
    ): Boolean {
        val previous = obj.components.map { it to it.config }
        ImGui.text("Components")
        if (ImGui.beginCombo("Add component", "Choose type")) {
            for (type in listOf(
                ComponentTypes.MESH_RENDERER,
                ComponentTypes.COLLIDER,
                ComponentTypes.RIGID_BODY,
                ComponentTypes.LIGHT,
                ComponentTypes.INTERACTABLE,
                ComponentTypes.BEHAVIOR,
                ComponentTypes.ANIMATOR,
                ComponentTypes.SOUND_SOURCE,
            )) {
                if (obj.components.none { it.config.type == type } && ImGui.selectable(type)) {
                    obj.components.add(Components.create(ComponentFile(type = type)))
                }
            }
            ImGui.endCombo()
        }
        for (component in obj.components.toList()) {
            var c = component.config
            ImGui.pushID(c.type)
            if (ImGui.collapsingHeader(c.type)) {
                if (ImGui.button("Remove")) obj.components.remove(component)
                when (c.type) {
                    ComponentTypes.COLLIDER -> {
                        val center = c.center.toFloatArray()
                        if (ImGui.dragFloat3("Center", center, 0.05f)) c = c.copy(center = center.toList())
                        val extents = c.halfExtents.toFloatArray()
                        if (ImGui.dragFloat3("Half extents", extents, 0.05f, 0.01f, 1000f)) {
                            c =
                                c.copy(halfExtents = extents.map { it.coerceIn(0.01f, 1000f) })
                        }
                        if (ImGui.beginCombo("Shape", c.shape)) {
                            for (shape in listOf(ColliderShapes.BOX, ColliderShapes.RAMP)) {
                                if (ImGui.selectable(shape)) {
                                    c =
                                        c.copy(shape = shape)
                                }
                            }
                            ImGui.endCombo()
                        }
                        val layer = ImInt(c.layer)
                        val mask = ImInt(c.mask)
                        if (ImGui.inputInt("Layer bits", layer)) c = c.copy(layer = layer.get())
                        if (ImGui.inputInt("Mask bits", mask)) c = c.copy(mask = mask.get())
                    }
                    ComponentTypes.RIGID_BODY -> {
                        if (ImGui.beginCombo("Body", c.body)) {
                            for (body in listOf(BodyTypes.STATIC, BodyTypes.DYNAMIC, BodyTypes.KINEMATIC, BodyTypes.TRIGGER)) {
                                if (ImGui.selectable(body)) {
                                    c =
                                        c.copy(body = body)
                                }
                            }
                            ImGui.endCombo()
                        }
                        if (ImGui.checkbox("Gravity", c.gravity)) c = c.copy(gravity = !c.gravity)
                    }
                    ComponentTypes.MESH_RENDERER, ComponentTypes.LIGHT -> {
                        val color = c.color.toFloatArray()
                        if (ImGui.colorEdit3("Color", color)) c = c.copy(color = color.toList())
                        if (c.type == ComponentTypes.MESH_RENDERER) {
                            c =
                                c.copy(
                                    specular = number("Specular", c.specular, 0f, 1f),
                                    shininess = number("Shininess", c.shininess, 1f, 256f),
                                )
                            c = alphaControls(c)
                            if (ImGui.beginCombo("Texture", c.texture ?: "None")) {
                                if (ImGui.selectable("None")) {
                                    c = c.copy(texture = null)
                                    obj.texture = null
                                    obj.textureRef = null
                                }
                                for (path in textures) {
                                    if (ImGui.selectable(path)) {
                                        try {
                                            obj.texture = assets.texture(path, c.alphaMode)
                                            obj.textureRef = path
                                            c = c.copy(texture = path)
                                        } catch (
                                            e: Exception,
                                        ) {
                                            error = e.message
                                        }
                                    }
                                }
                                ImGui.endCombo()
                            }
                            if (ImGui.beginCombo("Normal map", c.normalTexture ?: "None")) {
                                if (ImGui.selectable("None")) {
                                    c = c.copy(normalTexture = null)
                                    obj.normalTexture = null
                                }
                                for (path in textures) {
                                    if (ImGui.selectable(path)) {
                                        try {
                                            obj.normalTexture = assets.normalTexture(path)
                                            c = c.copy(normalTexture = path)
                                        } catch (
                                            e: Exception,
                                        ) {
                                            error = e.message
                                        }
                                    }
                                }
                                ImGui.endCombo()
                            }
                        } else {
                            if (ImGui.beginCombo("Kind", c.lightKind)) {
                                for (kind in listOf(LightKinds.DIRECTIONAL, LightKinds.POINT)) {
                                    if (ImGui.selectable(kind)) {
                                        c =
                                            c.copy(lightKind = kind)
                                    }
                                }
                                ImGui.endCombo()
                            }
                            c = c.copy(intensity = number("Intensity", c.intensity, 0f, 10f), range = number("Range", c.range, 0.1f, 1000f))
                            ImGui.textWrapped("Directional rays follow the object's local -Z axis.")
                        }
                    }
                    ComponentTypes.ANIMATOR -> c = animation.render(obj, c)
                    ComponentTypes.INTERACTABLE -> c = c.copy(distance = number("Pickup distance", c.distance, 0.1f, 20f))
                    ComponentTypes.SOUND_SOURCE -> {
                        c =
                            c.copy(
                                sound = sounds.combo("Sound", c.sound, "None"),
                                volume = number("Volume", c.volume, 0f, 1f),
                                range = number("Range", c.range, 1f, 1000f),
                            )
                        if (ImGui.checkbox("Loop", c.loop)) c = c.copy(loop = !c.loop)
                    }
                    ComponentTypes.BEHAVIOR -> {
                        if (ImGui.beginCombo("Behavior", c.behavior)) {
                            for (name in Components.behaviorNames()) {
                                // Settings belong to one behavior, so another one starts with its own defaults.
                                if (ImGui.selectable(name) && name != c.behavior) c = c.copy(behavior = name, custom = emptyMap())
                            }
                            ImGui.endCombo()
                        }
                        if (ImGui.beginCombo(
                                "Target",
                                scene.find(c.target)?.name ?: if (c.target == null) "None" else "Missing: ${c.target}",
                            )
                        ) {
                            if (ImGui.selectable("None")) c = c.copy(target = null)
                            for (target in scene.objects()) {
                                if (ImGui.selectable("${target.name}##${target.id}")) {
                                    c =
                                        c.copy(target = target.id.toString())
                                }
                            }
                            ImGui.endCombo()
                        }
                        c = c.copy(travel = number("Door travel", c.travel, 0f, 30f))
                        if (c.behavior == BehaviorTypes.DOOR || c.behavior == BehaviorTypes.EXIT) {
                            c = c.copy(sound = sounds.combo("Sound", c.sound, "Default"))
                        }
                        c = behaviorSettings(c)
                    }
                }
            }
            if (c != component.config) {
                if (c.type == ComponentTypes.BEHAVIOR &&
                    c.behavior != component.config.behavior
                ) {
                    obj.components[obj.components.indexOf(component)] = Components.create(c)
                } else {
                    component.config = c
                }
            }
            ImGui.popID()
        }
        var changed = previous.map { it.second } != obj.components.map { it.config }
        if (changed) {
            try {
                // The alpha mode decides which copy of the texture is used.
                assets.refreshTexture(obj)
            } catch (e: Exception) {
                error = e.message
                // Kept, the edit would make the scene fail to load on Play or undo.
                obj.components.clear()
                previous.forEach { (component, config) ->
                    component.config = config
                    obj.components.add(component)
                }
                changed = false
            }
        }
        error?.let { ImGui.textWrapped(it) }
        return changed
    }

    /** Draws the settings the behavior declares; a value equal to the default is not stored. */
    private fun behaviorSettings(config: ComponentFile): ComponentFile {
        var custom = config.custom
        for (setting in Components.settings(config.behavior)) {
            val current = custom[setting.name] ?: setting.default
            val value = settingControl(setting, current)
            if (value != current) {
                custom = if (value == setting.default) custom - setting.name else custom + (setting.name to value)
            }
        }
        return config.copy(custom = custom)
    }

    private fun settingControl(
        setting: BehaviorSetting,
        current: Any,
    ): Any {
        // The suffix keeps a setting from sharing its ImGui ID with a built-in control of the same name.
        val label = "${setting.name}##setting"
        return when (setting.type) {
            SettingType.NUMBER -> {
                val values = floatArrayOf((current as Double).toFloat())
                if (ImGui.dragFloat(label, values, 0.1f) && values[0].isFinite()) BehaviorSetting.stored(values[0]) else current
            }
            SettingType.BOOLEAN -> if (ImGui.checkbox(label, current as Boolean)) !current else current
            SettingType.TEXT -> {
                val input = ImString(current as String, current.toByteArray().size + TEXT_HEADROOM)
                if (ImGui.inputText(label, input)) input.get() else current
            }
        }
    }

    private fun alphaControls(config: ComponentFile): ComponentFile {
        var c = config
        if (ImGui.beginCombo("Alpha mode", c.alphaMode.name.lowercase())) {
            for (mode in AlphaMode.entries) {
                if (ImGui.selectable(mode.name.lowercase(), mode == c.alphaMode)) c = c.copy(alphaMode = mode)
            }
            ImGui.endCombo()
        }
        if (c.alphaMode == AlphaMode.MASK) c = c.copy(alphaCutoff = number("Alpha cutoff", c.alphaCutoff, 0f, 1f))
        if (c.alphaMode != AlphaMode.OPAQUE) c = c.copy(opacity = number("Opacity", c.opacity, 0f, 1f))
        return c
    }

    companion object {
        /** Bytes a text setting can grow by within one frame. */
        private const val TEXT_HEADROOM = 256

        fun number(
            label: String,
            value: Float,
            min: Float,
            max: Float,
        ): Float {
            val values = floatArrayOf(value)
            return if (ImGui.dragFloat(label, values, 0.02f, min, max)) values[0].coerceIn(min, max) else value
        }
    }
}
