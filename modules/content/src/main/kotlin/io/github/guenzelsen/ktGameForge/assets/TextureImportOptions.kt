package io.github.guenzelsen.ktGameForge.assets

import io.github.guenzelsen.ktGameForge.graphics.resource.TextureFilter

/** Import options stored in a texture's catalog settings. */
object TextureImportOptions {
    private const val FILTER = "filter"

    /** The magnification filter of a texture; pixelated unless set, also for unknown values. */
    fun filter(settings: Map<String, String>): TextureFilter = TextureFilter.entries.firstOrNull { it.name == settings[FILTER] } ?: TextureFilter.PIXELATED

    /** Returns [settings] with the magnification [filter]. */
    fun withFilter(
        settings: Map<String, String>,
        filter: TextureFilter,
    ): Map<String, String> = if (filter == TextureFilter.PIXELATED) settings - FILTER else settings + (FILTER to filter.name)
}
