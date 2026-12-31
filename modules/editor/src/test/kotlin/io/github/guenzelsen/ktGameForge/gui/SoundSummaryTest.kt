package io.github.guenzelsen.ktGameForge.gui

import io.github.guenzelsen.ktGameForge.io.AudioInfo
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SoundSummaryTest {
    @TempDir
    lateinit var folder: Path

    @Test
    fun `a file is inspected again only when it changes, even when it is damaged`() {
        var inspections = 0
        val summary =
            SoundSummary {
                inspections++
                if (Files.size(it) == 3L) throw IllegalArgumentException("damaged")
                AudioInfo(2, 8000, 1f)
            }
        val file = Files.writeString(folder.resolve("a.wav"), "bad")
        repeat(3) { assertEquals("damaged", summary.describe(file)) }
        assertEquals(1, inspections)
        Files.writeString(file, "repaired")
        repeat(3) { assertTrue("stereo, 8000 Hz" in summary.describe(file)) }
        assertEquals(2, inspections)
        Files.delete(file)
        assertTrue("missing" in summary.describe(file))
    }
}
