package io.github.guenzelsen.ktGameForge.gui

import imgui.ImGui
import imgui.type.ImBoolean
import imgui.type.ImFloat
import imgui.type.ImString
import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.assets.AssetWatcher
import io.github.guenzelsen.ktGameForge.assets.ModelDependencies
import io.github.guenzelsen.ktGameForge.assets.ModelImportOptions
import io.github.guenzelsen.ktGameForge.assets.ProjectFiles
import io.github.guenzelsen.ktGameForge.assets.TextureImportOptions
import io.github.guenzelsen.ktGameForge.audio.api.AudioOutput
import io.github.guenzelsen.ktGameForge.audio.api.PlayResult
import io.github.guenzelsen.ktGameForge.audio.api.SoundRequest
import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.graphics.resource.AlphaMode
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureFilter
import io.github.guenzelsen.ktGameForge.io.AudioFiles
import io.github.guenzelsen.ktGameForge.io.ImportSettings
import io.github.guenzelsen.ktGameForge.io.UpAxis
import io.github.guenzelsen.ktGameForge.kernel.RunMode
import io.github.guenzelsen.ktGameForge.persistence.Prefabs
import io.github.guenzelsen.ktGameForge.persistence.ScenePersistence
import io.github.guenzelsen.ktGameForge.scene.MeshRenderer
import java.nio.file.Path

/** Project asset search, previews, import and assignment controls. */
class AssetBrowserPanel(
    private val assets: AssetManager,
    private val session: EditorSession,
    private val gui: GuiSystem,
    private val report: (String?) -> Unit,
    private val audio: AudioOutput?,
    private val warn: (String) -> Unit = report,
) {
    private val importPathInput = ImString(512)
    private val assetSearch = ImString(256)
    private val assetRename = ImString(256)
    private var renameAssetId: String? = null
    private var selectedAssetId: String? = null
    private var assetTypeFilter = "All"
    private val importScale = ImFloat(1f)
    private var importUpAxis = UpAxis.Y
    private val importColliders = ImBoolean(true)
    private val importSkipColliders = ImString(512)
    private val autoReimport = ImBoolean(false)
    private val watcher = AssetWatcher()
    private val soundSummary = SoundSummary()
    private var nextPollNanos = 0L

    /**
     * Reimports changed asset files when auto reimport is on. Call once per frame on the graphics thread.
     * A failed reimport keeps the working asset and reports the error once per file change.
     */
    fun poll(nanoTime: Long = System.nanoTime()) {
        val project = assets.project
        if (!autoReimport.get() || project == null || session.mode != RunMode.EDIT || nanoTime < nextPollNanos) return
        nextPollNanos = nanoTime + POLL_INTERVAL_NANOS
        for (asset in watcher.poll(project)) {
            try {
                AssetReimporter.reimport(assets, session, asset).takeIf { it.isNotEmpty() }?.let { warn(it.joinToString("\n")) }
            } catch (
                error: Exception,
            ) {
                report("Auto reimport of '${asset.name}' failed: ${error.message}")
            }
        }
    }

    private fun notify(warnings: List<String>) {
        if (warnings.isEmpty()) report(null) else warn(warnings.joinToString("\n"))
    }

    /** Draws searchable project assets and their actions. */
    fun render() {
        val project =
            assets.project ?: run {
                ImGui.textDisabled("Open a project to import and organize assets.")
                return
            }
        if (ImGui.collapsingHeader("Import asset")) {
            ImGui.inputText("Model, texture or sound path", importPathInput)
            val gltf = ModelDependencies.isGltf(importPathInput.get().trim())
            if (gltf) {
                ImGui.inputFloat("Scale", importScale)
                if (ImGui.beginCombo("Up axis", importUpAxis.name)) {
                    for (axis in UpAxis.entries) if (ImGui.selectable(axis.name)) importUpAxis = axis
                    ImGui.endCombo()
                }
                ImGui.checkbox("Generate colliders", importColliders)
                if (importColliders.get()) ImGui.inputTextWithHint("##skip-colliders", "Nodes without collider (a|b)", importSkipColliders)
            }
            if (ImGui.button("Import")) {
                try {
                    var warnings = emptyList<String>()
                    val source = Path.of(importPathInput.get().trim()).toAbsolutePath().normalize()
                    val name = source.fileName.toString()
                    val asset =
                        if (name.endsWith(".obj", true) || ModelDependencies.isGltf(name)) {
                            val imported =
                                project.importModelReport(
                                    source,
                                    ModelImportOptions(
                                        ImportSettings(importScale.get(), importUpAxis),
                                        importColliders.get(),
                                        importSkipColliders
                                            .get()
                                            .split(
                                                ModelImportOptions.SEPARATOR,
                                            ).map(String::trim)
                                            .filter(String::isNotEmpty)
                                            .toSet(),
                                    ),
                                )
                            warnings = imported.warnings
                            imported.asset
                        } else if (AudioFiles.isAudio(name)) {
                            project.importAudio(source)
                        } else {
                            project.importTexture(source)
                        }
                    selectedAssetId = asset.id
                    notify(warnings)
                } catch (error: Exception) {
                    report(error.message ?: "Import failed")
                }
            }
        }
        ImGui.setNextItemWidth(-1f)
        ImGui.inputTextWithHint("##asset-search", "Search assets", assetSearch)
        if (ImGui.beginCombo("Type", assetTypeFilter)) {
            for (type in listOf("All", ProjectFiles.MODEL, ProjectFiles.TEXTURE, ProjectFiles.PREFAB, ProjectFiles.AUDIO)) {
                if (ImGui.selectable(type)) {
                    assetTypeFilter =
                        type
                }
            }
            ImGui.endCombo()
        }
        val visible =
            project.assets.filter { asset ->
                (assetTypeFilter == "All" || asset.type == assetTypeFilter) &&
                    (asset.name.contains(assetSearch.get(), true) || asset.path.contains(assetSearch.get(), true))
            }
        if (visible.isEmpty()) {
            ImGui.textDisabled(
                if (project.assets.isEmpty()) "No project assets yet. Import a model, texture or sound to begin." else "No assets match this search.",
            )
        }
        for ((type, entries) in visible.groupBy { it.type }) {
            val group =
                when (type) {
                    ProjectFiles.MODEL -> "Models"
                    ProjectFiles.TEXTURE -> "Textures"
                    ProjectFiles.PREFAB -> "Prefabs"
                    ProjectFiles.AUDIO -> "Sounds"
                    else -> "Other assets"
                }
            if (ImGui.treeNode(group)) {
                for ((id, name, _, path) in entries) {
                    if (ImGui.selectable("$name##$id", selectedAssetId == id)) selectedAssetId = id
                    EditorControls.tooltip(path)
                }
                ImGui.treePop()
            }
        }
        val selected = project.assets.firstOrNull { it.id == selectedAssetId } ?: return
        if (renameAssetId != selected.id) {
            assetRename.set(selected.name)
            renameAssetId = selected.id
        }
        ImGui.textWrapped("${selected.name} · ${selected.type}")
        ImGui.textDisabled("Source: ${Path.of(selected.path).fileName}")
        EditorControls.tooltip(selected.path)
        ImGui.inputText("Asset name", assetRename)
        if (ImGui.button("Rename asset")) {
            try {
                project.rename(selected.id, assetRename.get())
                report(null)
            } catch (error: Exception) {
                report(error.message)
            }
        }
        ImGui.sameLine()
        if (ImGui.button("Reimport")) {
            try {
                notify(AssetReimporter.reimport(assets, session, selected))
            } catch (
                error: Exception,
            ) {
                report(error.message ?: "Reimport failed")
            }
        }
        ImGui.checkbox("Auto reimport changed files", autoReimport)
        EditorControls.tooltip(
            "Reimports a model or texture when its project file changes on disk. A failed import keeps the working asset.",
        )
        val reference = project.reference(selected)
        if (selected.type == ProjectFiles.MODEL) {
            ImGui.text("Meshes: ${selected.meshNames.joinToString()}")
            try {
                ModelPreview.draw(assets.modelPreview(reference))
            } catch (error: Exception) {
                report(error.message)
            }
            if (ImGui.button("Insert model")) {
                try {
                    val prefab = selected.settings[ModelImportOptions.PREFAB]?.let(project::asset)
                    if (prefab == null) {
                        session.create(assets.modelObject(reference))
                    } else {
                        session.create(
                            ScenePersistence.buildObject(
                                Prefabs.instantiate(SceneFiles.read(project.resolve(prefab.path)), project.reference(prefab)),
                                assets,
                            ),
                        )
                    }
                    report(null)
                } catch (error: Exception) {
                    report(error.message)
                }
            }
        } else if (selected.type == ProjectFiles.TEXTURE) {
            // Reimporting frees the old texture, so it must happen before the preview puts it in the draw list.
            val smooth = TextureImportOptions.filter(selected.settings) == TextureFilter.SMOOTH
            if (ImGui.checkbox("Smooth filtering", smooth)) {
                try {
                    val filter = if (smooth) TextureFilter.PIXELATED else TextureFilter.SMOOTH
                    notify(AssetReimporter.changeFilter(assets, session, selected, filter))
                } catch (error: Exception) {
                    report(error.message)
                }
            }
            EditorControls.tooltip("Blend texels when seen close up instead of showing sharp pixels")
            try {
                val scale = ImGui.getFontSize() / 16f
                val previewSize = ImGui.getContentRegionAvailX().coerceIn(64f * scale, 140f * scale)
                gui.image(assets.texture(reference), previewSize, previewSize)
            } catch (error: Exception) {
                report(error.message)
            }
            if (ImGui.button("Assign to selected object")) {
                try {
                    val obj = requireNotNull(session.selected) { "Select an object first" }
                    val renderer = obj.component<MeshRenderer>()
                    // Loading comes first: if it fails, the object keeps its texture.
                    obj.texture = assets.texture(reference, renderer?.config?.alphaMode ?: AlphaMode.OPAQUE)
                    obj.textureRef = reference
                    renderer?.let { it.config = it.config.copy(texture = reference) }
                    session.commit()
                    report(null)
                } catch (error: Exception) {
                    report(error.message)
                }
            }
        } else if (selected.type == ProjectFiles.AUDIO) {
            drawSound(project.resolve(selected.path), reference)
        } else if (selected.type == ProjectFiles.PREFAB && ImGui.button("Instantiate linked")) {
            try {
                val file = SceneFiles.read(project.resolve(selected.path))
                session.create(ScenePersistence.buildObject(Prefabs.instantiate(file, reference), assets))
                report(null)
            } catch (error: Exception) {
                report(error.message ?: "Prefab instantiation failed")
            }
        }
    }

    /** Format details and playback controls for a sound asset. */
    private fun drawSound(
        file: Path,
        reference: String,
    ) {
        ImGui.textWrapped(soundSummary.describe(file))
        val output = audio ?: return
        if (ImGui.button("Play sound")) {
            output.stopEffects()
            when (val result = output.play(SoundRequest(reference))) {
                is PlayResult.Started -> report(null)
                is PlayResult.Failed -> report(result.reason)
                PlayResult.Busy -> report("Too many sounds are playing")
            }
        }
        ImGui.sameLine()
        if (ImGui.button("Stop sound")) output.stopEffects()
    }

    private companion object {
        const val POLL_INTERVAL_NANOS = 500_000_000L
    }
}
