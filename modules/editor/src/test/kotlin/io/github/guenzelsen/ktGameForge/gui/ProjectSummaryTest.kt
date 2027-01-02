package io.github.guenzelsen.ktGameForge.gui

import io.github.guenzelsen.ktGameForge.assets.ProjectFiles
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ProjectSummaryTest {
    @TempDir
    lateinit var directory: Path

    @Test
    fun `a readable project shows its title`() {
        val project = ProjectFiles.create(directory.resolve("tower")).also { it.retitle("The Tower") }

        val summary = ProjectSummary.of(project.root)
        assertEquals("The Tower", summary.title)
        assertNull(summary.problem)
    }

    @Test
    fun `missing and damaged projects stay listed with a problem`() {
        val damaged = ProjectFiles.create(directory.resolve("damaged")).root
        damaged.resolve(ProjectFiles.FILE_NAME).writeText("{")

        assertNotNull(ProjectSummary.of(damaged).problem)
        val missing = ProjectSummary.of(directory.resolve("missing"))
        assertEquals("missing", missing.title)
        assertNotNull(missing.problem)
    }
}
