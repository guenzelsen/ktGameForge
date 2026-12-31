package io.github.guenzelsen.ktGameForge.gui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class SystemFontTest {
    @Test
    fun `takes the first installed candidate`(
        @TempDir directory: Path,
    ) {
        val first = Files.createFile(directory.resolve("first.ttf"))
        val second = Files.createFile(directory.resolve("second.ttf"))

        assertEquals(first, SystemFont.find(listOf(directory.resolve("missing.ttf"), first, second)))
    }

    @Test
    fun `finds nothing without an installed candidate`(
        @TempDir directory: Path,
    ) {
        assertNull(SystemFont.find(listOf(directory.resolve("missing.ttf"), directory)) { null })
    }

    @Test
    fun `takes a TrueType fallback without an installed candidate`(
        @TempDir directory: Path,
    ) {
        val trueType = Files.createFile(directory.resolve("other.ttf"))
        val openType = Files.createFile(directory.resolve("other.otf"))

        assertEquals(trueType, SystemFont.find(emptyList()) { trueType })
        assertNull(SystemFont.find(emptyList()) { openType })
    }

    @Test
    fun `looks in the Windows directory on Windows`() {
        assertEquals(
            Path.of("D:", "Fonts", "segoeui.ttf"),
            SystemFont.candidates("Windows 11", "D:").first(),
        )
    }
}
