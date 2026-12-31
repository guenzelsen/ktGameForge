package io.github.guenzelsen.ktGameForge.gui

import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.scene.SceneFile
import java.nio.file.Files
import java.nio.file.Path

/** Sidecar recovery snapshots never replace the user's saved scene. */
object SceneRecovery {
    /** Returns the sidecar path for a saved scene. */
    fun path(scenePath: Path): Path = scenePath.resolveSibling("${scenePath.fileName}.recovery")

    /** Reports whether an explicit recovery choice is available. */
    fun available(scenePath: Path): Boolean = Files.isRegularFile(path(scenePath))

    /** Atomically stores the current edit snapshot. */
    fun write(
        scenePath: Path,
        file: SceneFile,
    ) {
        val target = path(scenePath)
        Files.createDirectories(target.toAbsolutePath().parent)
        SceneFiles.write(target, file)
    }

    /** Reads a previously stored edit snapshot. */
    fun read(scenePath: Path): SceneFile = SceneFiles.read(path(scenePath))

    /** Deletes recovery data after a successful save. */
    fun clear(scenePath: Path) {
        Files.deleteIfExists(path(scenePath))
    }
}
