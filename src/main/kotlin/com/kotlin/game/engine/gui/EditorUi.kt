package com.kotlin.game.engine.gui

import com.kotlin.game.engine.scene.GameObject
import com.kotlin.game.engine.scene.Scene
import imgui.ImGui
import imgui.flag.ImGuiTreeNodeFlags

class EditorUi(private val scene: Scene) {
    private var selectedObject: GameObject? = null

    fun render() {
        ImGui.begin("Scene Hierarchy")

        for (obj in scene.gameObjects) {
            drawObjectNode(obj)
        }

        if (ImGui.isMouseClicked(0) && ImGui.isWindowHovered() && !ImGui.isAnyItemHovered()) {
            selectedObject = null
        }
        ImGui.end()

        ImGui.begin("Inspector")
        if (selectedObject != null) {
            drawInspector(selectedObject!!)
        } else {
            ImGui.text("No object selected.")
        }
        ImGui.end()
    }

    private fun drawObjectNode(obj: GameObject) {
        // Flags: Is this node selected? Does it have children?
        var flags = ImGuiTreeNodeFlags.OpenOnArrow
        if (selectedObject == obj) {
            flags = flags or ImGuiTreeNodeFlags.Selected
        }

        // If no children, make it a "Leaf" (bullet point), otherwise a "Node" (arrow)
        if (obj.children.isEmpty()) {
            flags = flags or ImGuiTreeNodeFlags.Leaf
        }

        // Draw the tree node
        // The '##id' trick tells ImGui that "Cactus##123" and "Cactus##456" are different
        val isOpen = ImGui.treeNodeEx("${obj.name}#${obj.id}", flags)

        if (ImGui.isItemClicked()) {
            selectedObject = obj
        }

        if (isOpen) {
            for (child in obj.children) {
                drawObjectNode(child)
            }
            ImGui.treePop()
        }
    }

    private fun drawInspector(obj: GameObject) {
        ImGui.text("Name: ${obj.name}")
        ImGui.text("ID: ${obj.id}") // Added ID display
        ImGui.separator()

        // TRANSFORM CONTROLS
        // We need float arrays for ImGui to write into
        val pos = floatArrayOf(obj.transform.position.x, obj.transform.position.y, obj.transform.position.z)
        val rot = floatArrayOf(obj.transform.rotation.x, obj.transform.rotation.y, obj.transform.rotation.z)
        val scale = floatArrayOf(obj.transform.scale.x, obj.transform.scale.y, obj.transform.scale.z)

        if (ImGui.dragFloat3("Position", pos, 0.1f)) {
            obj.transform.position.set(pos[0], pos[1], pos[2])
        }

        if (ImGui.dragFloat3("Rotation", rot, 1.0f)) {
            obj.transform.rotation.set(rot[0], rot[1], rot[2])
        }

        if (ImGui.dragFloat3("Scale", scale, 0.1f)) {
            obj.transform.scale.set(scale[0], scale[1], scale[2])
        }

        ImGui.separator()

        // PHYSICS CONTROLS
        // ImGui.checkbox returns true if the value changed
        if (ImGui.checkbox("Use Gravity", obj.useGravity)) {
            obj.useGravity = !obj.useGravity
        }
    }
}
