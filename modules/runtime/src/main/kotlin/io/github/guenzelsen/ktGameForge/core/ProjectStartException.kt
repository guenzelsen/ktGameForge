package io.github.guenzelsen.ktGameForge.core

import java.nio.file.FileSystemException

/** The project could not be started; nothing is running and its resources are released. */
class ProjectStartException(
    override val cause: Exception,
) : RuntimeException(describe(cause), cause) {
    private companion object {
        /** The message of a file system error is often only the path. */
        fun describe(cause: Exception) = if (cause is FileSystemException) cause.toString() else cause.message ?: cause.toString()
    }
}
