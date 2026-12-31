package io.github.guenzelsen.ktGameForge.io

import java.nio.file.Path

/** Reads and writes whole text documents by path; the port through which scene and project files reach storage. */
interface TextStore {
    /** Returns the UTF-8 text at [path]; throws [java.io.IOException] when it cannot be read. */
    fun read(path: Path): String

    /** Replaces the document at [path] with [contents] so readers never see a partial write. */
    fun write(
        path: Path,
        contents: String,
    )
}
