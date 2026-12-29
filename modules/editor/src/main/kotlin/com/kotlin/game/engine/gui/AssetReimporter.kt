package com.kotlin.game.engine.gui

import com.kotlin.game.engine.assets.AssetManager
import com.kotlin.game.engine.assets.ModelImportOptions
import com.kotlin.game.engine.assets.ProjectAsset
import com.kotlin.game.engine.assets.ProjectFiles
import com.kotlin.game.engine.assets.TextureImportOptions
import com.kotlin.game.engine.document.SceneFiles
import com.kotlin.game.engine.graphics.resource.TextureFilter
import com.kotlin.game.engine.io.AudioFiles
import com.kotlin.game.engine.persistence.Prefabs

/** Reimports a project asset and updates linked prefab instances in the open scene as one undoable edit. */
object AssetReimporter {
    /** Changes the magnification filter of a texture and reimports it; if that fails, the setting stays as it was. */
    fun changeFilter(
        assets: AssetManager,
        session: EditorSession,
        texture: ProjectAsset,
        filter: TextureFilter,
    ): List<String> {
        val project = requireNotNull(assets.project) { "Open a project to reimport assets" }
        project.replace(texture.copy(settings = TextureImportOptions.withFilter(texture.settings, filter)))
        try {
            return reimport(assets, session, project.asset(texture.id))
        } catch (error: Exception) {
            project.replace(texture)
            throw error
        }
    }

    /**
     * Reimports [asset] through the failure-safe path. For a glTF model with a generated prefab, linked instances are
     * refreshed from the regenerated source, so instance overrides survive. Call on the graphics thread.
     * Returns warnings about imported data that is not rendered yet; throws and keeps the working asset on failure.
     */
    fun reimport(
        assets: AssetManager,
        session: EditorSession,
        asset: ProjectAsset,
    ): List<String> {
        val project = requireNotNull(assets.project) { "Open a project to reimport assets" }
        if (asset.type == ProjectFiles.AUDIO) {
            // Nothing is cached here: the audio output decodes a changed file again when it next plays.
            AudioFiles.inspect(project.resolve(asset.path))
            return emptyList()
        }
        val warnings = assets.reimport(project.reference(asset), session.scene)
        val prefab = project.asset(asset.id).settings[ModelImportOptions.PREFAB]?.let(project::asset)
        if (prefab == null) {
            session.commit()
        } else {
            val source = SceneFiles.read(project.resolve(prefab.path))
            val link = project.reference(prefab)
            session.replaceObjects { if (it.prefabLink?.asset == link) Prefabs.refresh(it, source) else it }
        }
        return warnings
    }
}
