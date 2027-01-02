package io.github.guenzelsen.ktGameForge.assets

import java.nio.file.Files
import java.nio.file.Path

/** Reads and writes the bundled files that new projects start from. */
internal object TemplateFiles {
    private const val RESOURCES = "/game-template"

    /** The text of a bundled template. */
    fun read(resource: String): String =
        checkNotNull(javaClass.getResourceAsStream("$RESOURCES/$resource")) { "Missing game template $resource" }
            .bufferedReader()
            .use { it.readText() }

    /** Writes a template to [target], with the keys of [values] replaced. */
    fun write(
        resource: String,
        target: Path,
        values: Map<String, String> = emptyMap(),
    ) {
        Files.createDirectories(target.parent)
        Files.writeString(target, values.entries.fold(read(resource)) { text, (key, value) -> text.replace(key, value) })
    }
}
