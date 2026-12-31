package io.github.guenzelsen.ktGameForge.gui

import org.junit.jupiter.api.io.TempDir
import java.net.URI
import java.nio.file.Path
import java.util.jar.JarOutputStream
import java.util.zip.ZipEntry
import kotlin.io.path.createDirectories
import kotlin.io.path.createFile
import kotlin.io.path.createParentDirectories
import kotlin.io.path.outputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ShaderSourceDirectoryTest {
    @TempDir
    lateinit var root: Path

    @Test
    fun `finds the sources above the jar the shaders were loaded from`() {
        val sources = createSources()
        val jar = root.resolve("engine/build/libs/runtime.jar").createParentDirectories()
        JarOutputStream(jar.outputStream()).use { it.putNextEntry(ZipEntry(SHADER)) }

        assertEquals(sources, ShaderSourceDirectory.locate(URI("jar:${jar.toUri()}!/$SHADER").toURL()))
    }

    @Test
    fun `finds the sources above a resource directory`() {
        val sources = createSources()
        val built = root.resolve("engine/build/resources/main/$SHADER").createParentDirectories().createFile()

        assertEquals(sources, ShaderSourceDirectory.locate(built.toUri().toURL()))
    }

    @Test
    fun `finds nothing outside an engine checkout`() {
        val installed = root.resolve("game/$SHADER").createParentDirectories().createFile()

        assertNull(ShaderSourceDirectory.locate(installed.toUri().toURL()))
    }

    private fun createSources(): Path {
        val sources = root.resolve("engine/src/main/resources/shaders").createDirectories()
        sources.resolve("vulkan/scene.vert").createParentDirectories().createFile()
        return sources
    }

    private companion object {
        const val SHADER = "shaders/vulkan/scene.vert"
    }
}
