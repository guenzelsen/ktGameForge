package io.github.guenzelsen.ktGameForge.scene

import io.github.guenzelsen.ktGameForge.assets.ProjectFiles
import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.persistence.ProjectExports
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class ProjectLevelsTest {
    @TempDir lateinit var temporary: Path

    private fun document(json: String): Path {
        val root = temporary.resolve("written-by-hand")
        Files.createDirectories(root)
        Files.writeString(root.resolve("project.json"), json)
        return root
    }

    @Test fun `a project without an id is rejected`() {
        val root = document("""{"version":1,"levels":["scenes/main.scene.json"],"assets":[]}""")
        val error = assertFailsWith<IllegalArgumentException> { ProjectFiles.open(root) }
        assertEquals("Project needs a valid id", error.message)
    }

    @Test fun `a project without levels is rejected`() {
        val root = document("""{"version":1,"id":"${Uuid.random()}","assets":[]}""")
        val error = assertFailsWith<IllegalArgumentException> { ProjectFiles.open(root) }
        assertEquals("Project needs at least one level", error.message)
    }

    @Test fun `adding a level keeps the first and every level is exported`() {
        val project = ProjectFiles.create(temporary.resolve("new"))
        val _ = Uuid.parse(project.id)
        SceneFiles.write(project.root.resolve("scenes/two.scene.json"), SceneFile())
        project.reorderLevels(project.levels + "scenes/two.scene.json")
        project.retitle("Two Rooms")
        val exported = ProjectFiles.open(ProjectExports.export(project, temporary.resolve("export")))
        assertEquals(listOf("scenes/main.scene.json", "scenes/two.scene.json"), exported.levels)
        assertEquals("Two Rooms", exported.title)
        assertTrue(Files.isRegularFile(exported.root.resolve("scenes/two.scene.json")))
        project.reorderLevels(project.levels.reversed())
        assertEquals(project.root.resolve("scenes/two.scene.json"), project.startupScene)
        assertFailsWith<IllegalArgumentException> { project.reorderLevels(emptyList()) }
        assertFailsWith<IllegalArgumentException> { project.reorderLevels(listOf("scenes/absent.scene.json")) }
    }

    @Test fun `null fields are rejected when opening`() {
        val id = Uuid.random()
        val level = "scenes/main.scene.json"
        listOf(
            """{"version":1,"id":"$id","title":null,"levels":["$level"],"assets":[]}""",
            """{"version":1,"id":"$id","levels":null,"assets":[]}""",
            """{"version":1,"id":"$id","levels":["$level",null],"assets":[]}""",
        ).forEach { json -> assertFailsWith<IllegalArgumentException>(json) { ProjectFiles.open(document(json)) } }
    }

    @Test fun `a change that cannot be written is not kept`() {
        val project = ProjectFiles.create(temporary.resolve("unwritable"))
        SceneFiles.write(project.resolve("scenes/two.scene.json"), SceneFile())
        val title = project.title
        val levels = project.levels
        // A folder with content where project.json belongs cannot be replaced.
        val document = project.root.resolve(ProjectFiles.FILE_NAME)
        Files.delete(document)
        Files.createDirectories(document.resolve("blocker"))
        assertFails { project.retitle("Changed") }
        assertFails { project.reorderLevels(levels + "scenes/two.scene.json") }
        assertEquals(title, project.title)
        assertEquals(levels, project.levels)
    }

    @Test fun `several missing levels can be removed one at a time`() {
        val project = ProjectFiles.create(temporary.resolve("missing"))
        val first = project.levels.single()
        val others = listOf("scenes/two.scene.json", "scenes/three.scene.json")
        others.forEach { SceneFiles.write(project.resolve(it), SceneFile()) }
        project.reorderLevels(project.levels + others)
        others.forEach { Files.delete(project.resolve(it)) }
        assertFailsWith<IllegalArgumentException> { project.reorderLevels(others + first) }
        project.reorderLevels(listOf(first, others[1]))
        project.reorderLevels(listOf(first))
        assertEquals(listOf(first), ProjectFiles.open(project.root).levels)
    }

    @Test fun `an invalid scene can be neither added nor moved to the top`() {
        val project = ProjectFiles.create(temporary.resolve("invalid"))
        val first = project.levels.single()
        val other = "scenes/two.scene.json"
        Files.writeString(project.resolve(other), """{"version":3,"objects":[]}""")
        assertFailsWith<IllegalArgumentException> { project.reorderLevels(listOf(first, other)) }
        SceneFiles.write(project.resolve(other), SceneFile())
        project.reorderLevels(listOf(first, other))
        Files.writeString(project.resolve(other), "not a scene")
        assertFailsWith<IllegalArgumentException> { project.reorderLevels(listOf(other, first)) }
        assertEquals(listOf(first, other), ProjectFiles.open(project.root).levels)
    }

    @Test fun `validation names the broken level`() {
        val project = ProjectFiles.create(temporary.resolve("broken"))
        SceneFiles.write(project.root.resolve("scenes/two.scene.json"), SceneFile())
        project.reorderLevels(project.levels + "scenes/two.scene.json")
        Files.writeString(project.root.resolve("scenes/two.scene.json"), "not a scene")
        assertTrue(ProjectExports.validate(project).single().startsWith("Level scenes/two.scene.json: "))
    }
}
