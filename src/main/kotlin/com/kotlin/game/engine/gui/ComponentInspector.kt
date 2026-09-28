package com.kotlin.game.engine.gui

import com.kotlin.game.engine.scene.*
import imgui.ImGui
import imgui.type.ImInt

class ComponentInspector(private val assets: AssetManager) {
    private val textures = javaClass.getResourceAsStream("/assets.txt")?.bufferedReader()?.use { it.readLines() }
        .orEmpty().filter { it.endsWith(".png", true) || it.endsWith(".jpg", true) }
    var error: String? = null
    fun render(obj: GameObject, scene: Scene) {
        ImGui.text("Components")
        if (ImGui.beginCombo("Add component", "Choose type")) {
            for (type in listOf("meshRenderer", "collider", "rigidBody", "light", "interactable", "behavior")) {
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
                    "collider" -> {
                        val center = c.center.toFloatArray()
                        if (ImGui.dragFloat3("Center", center, 0.05f)) c = c.copy(center = center.toList())
                        val extents = c.halfExtents.toFloatArray()
                        if (ImGui.dragFloat3("Half extents", extents, 0.05f, 0.01f, 1000f)) c = c.copy(halfExtents = extents.map { it.coerceIn(0.01f, 1000f) })
                        val layer = ImInt(c.layer); val mask = ImInt(c.mask)
                        if (ImGui.inputInt("Layer bits", layer)) c = c.copy(layer = layer.get())
                        if (ImGui.inputInt("Mask bits", mask)) c = c.copy(mask = mask.get())
                    }
                    "rigidBody" -> {
                        if (ImGui.beginCombo("Body", c.body)) {
                            for (body in listOf("static", "dynamic", "trigger")) if (ImGui.selectable(body)) c = c.copy(body = body)
                            ImGui.endCombo()
                        }
                        if (ImGui.checkbox("Gravity", c.gravity)) c = c.copy(gravity = !c.gravity)
                    }
                    "meshRenderer", "light" -> {
                        val color = c.color.toFloatArray()
                        if (ImGui.colorEdit3("Color", color)) c = c.copy(color = color.toList())
                        if (c.type == "meshRenderer") {
                            c = c.copy(specular = number("Specular", c.specular, 0f, 1f), shininess = number("Shininess", c.shininess, 1f, 256f))
                            if (ImGui.beginCombo("Texture", c.texture ?: "None")) {
                                if (ImGui.selectable("None")) { c = c.copy(texture = null); obj.texture = null; obj.textureRef = null }
                                for (path in textures) if (ImGui.selectable(path)) {
                                    try { obj.texture = assets.texture(path); obj.textureRef = path; c = c.copy(texture = path) }
                                    catch (e: Exception) { error = e.message }
                                }
                                ImGui.endCombo()
                            }
                        } else {
                            if (ImGui.beginCombo("Kind", c.lightKind)) {
                                for (kind in listOf("directional", "point")) if (ImGui.selectable(kind)) c = c.copy(lightKind = kind)
                                ImGui.endCombo()
                            }
                            c = c.copy(intensity = number("Intensity", c.intensity, 0f, 10f), range = number("Range", c.range, 0.1f, 1000f))
                            ImGui.textWrapped("Directional rays follow the object's local -Z axis.")
                        }
                    }
                    "interactable" -> c = c.copy(distance = number("Pickup distance", c.distance, 0.1f, 20f))
                    "behavior" -> {
                        if (ImGui.beginCombo("Behavior", c.behavior)) {
                            for (name in Components.behaviorNames()) if (ImGui.selectable(name)) c = c.copy(behavior = name)
                            ImGui.endCombo()
                        }
                        if (ImGui.beginCombo("Target", scene.find(c.target)?.name ?: "None")) {
                            if (ImGui.selectable("None")) c = c.copy(target = null)
                            for (target in scene.objects()) if (ImGui.selectable("${target.name}##${target.id}")) c = c.copy(target = target.id.toString())
                            ImGui.endCombo()
                        }
                        c = c.copy(travel = number("Door travel", c.travel, 0f, 30f))
                    }
                }
            }
            if (c != component.config) {
                if (c.type == "behavior" && c.behavior != component.config.behavior) obj.components[obj.components.indexOf(component)] = Components.create(c)
                else component.config = c
            }
            ImGui.popID()
        }
        error?.let { ImGui.textWrapped(it) }
    }

    companion object {
        fun number(label: String, value: Float, min: Float, max: Float): Float {
            val values = floatArrayOf(value)
            return if (ImGui.dragFloat(label, values, 0.02f, min, max)) values[0].coerceIn(min, max) else value
        }
    }
}
