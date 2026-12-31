package io.github.guenzelsen.ktGameForge.io

import java.nio.file.Files
import java.nio.file.Path

/** Stores documents as files, replacing them atomically through [AtomicFiles]. */
object FileTextStore : TextStore {
    override fun read(path: Path): String = Files.readString(path)

    override fun write(
        path: Path,
        contents: String,
    ) = AtomicFiles.write(path, contents)
}
