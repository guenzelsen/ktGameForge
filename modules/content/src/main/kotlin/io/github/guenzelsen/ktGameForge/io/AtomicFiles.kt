package io.github.guenzelsen.ktGameForge.io

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/** Replaces a document only after its complete contents are written beside it. */
object AtomicFiles {
    /** Writes UTF-8 content using an atomic same-directory replacement. */
    fun write(
        path: Path,
        contents: String,
    ) {
        val target = path.toAbsolutePath().normalize()
        val temporary = Files.createTempFile(target.parent, ".${target.fileName}.", ".tmp")
        try {
            Files.writeString(temporary, contents, StandardCharsets.UTF_8)
            Files.move(temporary, target, ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }
}
