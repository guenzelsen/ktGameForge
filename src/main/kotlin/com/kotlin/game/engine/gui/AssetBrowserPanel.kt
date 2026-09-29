package com.kotlin.game.engine.gui

import com.kotlin.game.engine.scene.*
import imgui.ImGui
import imgui.type.ImString
import java.nio.file.Path

/** Project asset search, previews, import and assignment controls. */
class AssetBrowserPanel(
    private val assets: AssetManager,
    private val session: EditorSession,
    private val report: (String?) -> Unit
) {
    private val importPathInput = ImString(512)
    private val assetSearch = ImString(256)
    private val assetRename = ImString(256)
    private var renameAssetId: String? = null
    private var selectedAssetId: String? = null
    private var assetTypeFilter = "All"

    /** Draws searchable project assets and their actions. */
    fun render() {
        val project = assets.project ?: return
        ImGui.separator()
        ImGui.text("Project assets")
        ImGui.inputText("Import OBJ or texture path", importPathInput)
        if (ImGui.button("Import")) {
            try {
                val source = Path.of(importPathInput.get()).toAbsolutePath().normalize()
                val asset = if (source.fileName.toString().endsWith(".obj", true)) project.importModel(source) else project.importTexture(source)
                selectedAssetId = asset.id
                report(null)
            } catch (error: Exception) { report(error.message ?: "Import failed") }
        }
        ImGui.inputText("Search assets", assetSearch)
        if (ImGui.beginCombo("Type", assetTypeFilter)) {
            for (type in listOf("All", ProjectFiles.MODEL, ProjectFiles.TEXTURE)) if (ImGui.selectable(type)) assetTypeFilter = type
            ImGui.endCombo()
        }
        val visible = project.assets.filter { asset ->
            (assetTypeFilter == "All" || asset.type == assetTypeFilter) &&
                (asset.name.contains(assetSearch.get(), true) || asset.path.contains(assetSearch.get(), true))
        }
        for ((folder, entries) in visible.groupBy { Path.of(it.path).parent.toString() }) {
            if (ImGui.treeNode(folder)) {
                for (asset in entries) {
                    if (ImGui.selectable("${asset.name} (${asset.type})##${asset.id}", selectedAssetId == asset.id)) selectedAssetId = asset.id
                }
                ImGui.treePop()
            }
        }
        val selected = project.assets.firstOrNull { it.id == selectedAssetId } ?: return
        if (renameAssetId != selected.id) { assetRename.set(selected.name); renameAssetId = selected.id }
        ImGui.textWrapped(selected.path)
        ImGui.inputText("Asset name", assetRename)
        if (ImGui.button("Rename asset")) {
            try { project.rename(selected.id, assetRename.get()); report(null) }
            catch (error: Exception) { report(error.message) }
        }
        ImGui.sameLine()
        if (ImGui.button("Reimport")) {
            try { assets.reimport(project.reference(selected), session.scene); session.commit(); report(null) }
            catch (error: Exception) { report(error.message ?: "Reimport failed") }
        }
        val reference = project.reference(selected)
        if (selected.type == ProjectFiles.MODEL) {
            ImGui.text("Meshes: ${selected.meshNames.joinToString()}")
            try { ModelPreview.draw(assets.modelPreview(reference)) }
            catch (error: Exception) { report(error.message) }
            if (ImGui.button("Insert model")) {
                try { session.create(assets.modelObject(reference)); report(null) }
                catch (error: Exception) { report(error.message) }
            }
        } else {
            try { assets.texture(reference).previewHandle?.let { ImGui.image(it, 96f, 96f) } }
            catch (error: Exception) { report(error.message) }
            if (ImGui.button("Assign to selected object")) {
                try {
                    val obj = requireNotNull(session.selected) { "Select an object first" }
                    obj.texture = assets.texture(reference)
                    obj.textureRef = reference
                    obj.component<MeshRenderer>()?.let { it.config = it.config.copy(texture = reference) }
                    session.commit()
                    report(null)
                } catch (error: Exception) { report(error.message) }
            }
        }
    }

}
