package com.kotlin.game.engine.gui

import com.kotlin.game.engine.assets.AssetManager
import com.kotlin.game.engine.assets.ProjectFiles
import com.kotlin.game.engine.document.SceneFiles
import com.kotlin.game.engine.persistence.Prefabs
import com.kotlin.game.engine.persistence.ScenePersistence
import com.kotlin.game.engine.scene.MeshRenderer
import imgui.ImGui
import imgui.type.ImString
import java.nio.file.Path

/** Project asset search, previews, import and assignment controls. */
class AssetBrowserPanel(
    private val assets: AssetManager,
    private val session: EditorSession,
    private val gui: GuiSystem,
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
        val project = assets.project ?: run {
            ImGui.textDisabled("Open a project to import and organize assets.")
            return
        }
        if (ImGui.collapsingHeader("Import asset")) {
            ImGui.inputText("OBJ or texture path", importPathInput)
            if (ImGui.button("Import")) {
                try {
                    val source = Path.of(importPathInput.get()).toAbsolutePath().normalize()
                    val asset = if (source.fileName.toString().endsWith(".obj", true)) project.importModel(source) else project.importTexture(source)
                    selectedAssetId = asset.id
                    report(null)
                } catch (error: Exception) { report(error.message ?: "Import failed") }
            }
        }
        ImGui.setNextItemWidth(-1f)
        ImGui.inputTextWithHint("##asset-search", "Search assets", assetSearch)
        if (ImGui.beginCombo("Type", assetTypeFilter)) {
            for (type in listOf("All", ProjectFiles.MODEL, ProjectFiles.TEXTURE, ProjectFiles.PREFAB)) if (ImGui.selectable(type)) assetTypeFilter = type
            ImGui.endCombo()
        }
        val visible = project.assets.filter { asset ->
            (assetTypeFilter == "All" || asset.type == assetTypeFilter) &&
                (asset.name.contains(assetSearch.get(), true) || asset.path.contains(assetSearch.get(), true))
        }
        if (visible.isEmpty()) ImGui.textDisabled(if (project.assets.isEmpty()) "No project assets yet. Import an OBJ or texture to begin." else "No assets match this search.")
        for ((type, entries) in visible.groupBy { it.type }) {
            val group = when (type) {
                ProjectFiles.MODEL -> "Models"
                ProjectFiles.TEXTURE -> "Textures"
                ProjectFiles.PREFAB -> "Prefabs"
                else -> "Other assets"
            }
            if (ImGui.treeNode(group)) {
                for (asset in entries) {
                    if (ImGui.selectable("${asset.name}##${asset.id}", selectedAssetId == asset.id)) selectedAssetId = asset.id
                    EditorControls.tooltip(asset.path)
                }
                ImGui.treePop()
            }
        }
        val selected = project.assets.firstOrNull { it.id == selectedAssetId } ?: return
        if (renameAssetId != selected.id) { assetRename.set(selected.name); renameAssetId = selected.id }
        ImGui.textWrapped("${selected.name} · ${selected.type}")
        ImGui.textDisabled("Source: ${Path.of(selected.path).fileName}")
        EditorControls.tooltip(selected.path)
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
        } else if (selected.type == ProjectFiles.TEXTURE) {
            try {
                val scale = ImGui.getFontSize() / 16f
                val previewSize = ImGui.getContentRegionAvailX().coerceIn(64f * scale, 140f * scale)
                gui.image(assets.texture(reference), previewSize, previewSize)
            }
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
        } else if (selected.type == ProjectFiles.PREFAB && ImGui.button("Instantiate linked")) {
            try {
                val file = SceneFiles.read(project.resolve(selected.path))
                session.create(ScenePersistence.buildObject(Prefabs.instantiate(file, reference), assets))
                report(null)
            } catch (error: Exception) { report(error.message ?: "Prefab instantiation failed") }
        }
    }

}
