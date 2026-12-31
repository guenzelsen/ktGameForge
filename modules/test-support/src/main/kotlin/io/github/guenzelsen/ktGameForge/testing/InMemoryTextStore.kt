package io.github.guenzelsen.ktGameForge.testing

import io.github.guenzelsen.ktGameForge.io.TextStore
import java.io.IOException
import java.nio.file.Path

/** A [TextStore] that keeps documents in memory, so persistence can be tested without touching the disk. */
class InMemoryTextStore : TextStore {
    val documents = LinkedHashMap<Path, String>()

    override fun read(path: Path): String = documents[path] ?: throw IOException("No document at $path")

    override fun write(
        path: Path,
        contents: String,
    ) {
        documents[path] = contents
    }
}
