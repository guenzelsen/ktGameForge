package io.github.guenzelsen.ktGameForge.graphics.vulkan

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/** Extracts classpath resources into a temporary directory for loaders that need a file path. */
internal class ClasspathFiles : AutoCloseable {
    private val directory = Files.createTempDirectory("vulkan-probe-")

    /** Returns a file with the contents of the classpath resource at [path]. */
    fun file(path: String): Path =
        directory.resolve(path.substringAfterLast('/')).also { target ->
            checkNotNull(ClasspathFiles::class.java.getResourceAsStream("/$path")) { "Missing bundled resource '$path'" }
                .use { Files.copy(it, target, REPLACE_EXISTING) }
        }

    override fun close() {
        directory.toFile().deleteRecursively()
    }
}
