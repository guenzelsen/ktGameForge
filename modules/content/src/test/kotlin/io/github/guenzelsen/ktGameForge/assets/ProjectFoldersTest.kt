package io.github.guenzelsen.ktGameForge.assets

import io.github.guenzelsen.ktGameForge.document.SceneFiles
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.createDirectory
import kotlin.io.path.createParentDirectories
import kotlin.io.path.createSymbolicLinkPointingTo
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProjectFoldersTest {
    @TempDir
    lateinit var temporary: Path

    /** The temporary folder itself can be a link, such as on macOS. */
    private lateinit var root: Path

    @BeforeTest
    fun resolveRoot() {
        root = temporary.toRealPath()
    }

    @Test
    fun `a title becomes a folder name`() {
        assertEquals("my-game", ProjectFolders.folderName(" My Game! "))
        assertEquals("lowe-3d", ProjectFolders.folderName("Löwe 3D"))
        assertEquals("", ProjectFolders.folderName("!?"))
    }

    @Test
    fun `a typed path may start at the home folder`() {
        val home = Path.of(System.getProperty("user.home")).toAbsolutePath().normalize()
        assertEquals(home, ProjectFolders.path("~"))
        assertEquals(home.resolve("games"), ProjectFolders.path(" ~/games "))
        assertFailsWith<IllegalArgumentException> { ProjectFolders.path(" ") }
    }

    @Test
    fun `a project without code is only the project folder`() {
        val project = ProjectFolders.create(root.resolve("games"), "Tower % Climb", engine = null)

        assertEquals(root.resolve("games/tower-climb"), project.root)
        assertEquals("Tower % Climb", ProjectFiles.open(project.root).title)
        assertNull(GameRepository.of(project.root))
    }

    @Test
    fun `a game with code is a repository that builds against the engine`() {
        val engine = createEngine("grün engine")
        val project = ProjectFolders.create(root, "Tower", engine)

        val repository = root.resolve("tower")
        assertEquals(repository.resolve("game"), project.root)
        assertEquals(repository, GameRepository.of(project.root)?.root)
        assertTrue("rootProject.name = \"tower\"" in repository.resolve("settings.gradle.kts").readText())
        assertTrue("engineDirectory=../gr\\u00fcn engine" in repository.resolve("gradle.properties").readText())
        assertTrue(repository.resolve(".gitignore").exists())
        assertTrue(repository.resolve("src/main/kotlin/Main.kt").exists())
        assertTrue(Files.isExecutable(repository.resolve("gradlew")))
        assertEquals(project.root, ProjectFolders.existing(repository).root)
    }

    @Test
    fun `the example of a project without code is a level the engine can read`() {
        val project = ProjectFolders.create(root, "Tower", engine = null, ProjectTemplate.EXAMPLE)

        assertEquals(listOf("Floor", "Cube", "Sun"), SceneFiles.read(project.startupScene).objects.map { it.name })
        assertEquals(emptyList(), ProjectFolders.create(root, "Empty", engine = null).let { SceneFiles.read(it.startupScene).objects })
    }

    @Test
    fun `the example of a game with code names a behavior that its code declares`() {
        val project = ProjectFolders.create(root, "Tower", createEngine("engine"), ProjectTemplate.EXAMPLE)

        val sources = root.resolve("tower/src/main/kotlin")
        assertTrue("\"behavior\": \"spinner\"" in project.startupScene.readText())
        assertTrue("@GameBehavior(\"spinner\")" in sources.resolve("Spinner.kt").readText())
        assertTrue("BOOST" in sources.resolve("Controls.kt").readText())
        assertFalse(
            ProjectFolders
                .create(root, "Empty", root.resolve("engine"))
                .root
                .resolveSibling("src/main/kotlin/Spinner.kt")
                .exists(),
        )
    }

    @Test
    fun `existing files are not touched`() {
        val file = root.resolve("tower/notes.txt").createParentDirectories()
        file.writeText("mine")

        assertFailsWith<IllegalArgumentException> { ProjectFolders.create(root, "Tower", engine = null) }
        assertEquals(listOf(file), Files.list(file.parent).use { it.toList() })
    }

    @Test
    fun `a failed creation leaves nothing behind`() {
        val engine = createEngine("engine")
        Files.delete(engine.resolve("gradlew.bat"))

        assertFailsWith<Exception> { ProjectFolders.create(root, "Tower", engine) }
        assertFalse(root.resolve("tower").exists())

        root.resolve("tower").createDirectory()
        assertFailsWith<Exception> { ProjectFolders.create(root, "Tower", engine) }
        assertEquals(emptyList(), Files.list(root.resolve("tower")).use { it.toList() })
    }

    @Test
    fun `a game in a subproject uses the wrapper of the build it belongs to`() {
        val repository = ProjectFolders.create(root, "Tower", createEngine("engine")).root.parent
        val application = repository.resolve("app").createDirectory()
        Files.move(repository.resolve("build.gradle.kts"), application.resolve("build.gradle.kts"))
        val project = ProjectFiles.create(application.resolve("game"))

        val found = GameRepository.of(project.root)
        assertEquals(application, found?.root)
        assertEquals(repository, found?.wrapper?.parent)
    }

    @Test
    fun `only the folder above the project can be its repository`() {
        val engine = createEngine("engine")
        engine.resolve("build.gradle.kts").writeText("plugins { id(\"io.github.guenzelsen.kt-game-forge\") }")
        val sample = ProjectFiles.create(engine.resolve("samples/rooms"))

        assertNull(GameRepository.of(sample.root))
    }

    @Test
    fun `scanning finds readable projects and skips everything else`() {
        val first = ProjectFiles.create(root.resolve("a/first")).root
        val nested = ProjectFiles.create(root.resolve("game-repository/game")).root
        ProjectFiles.create(root.resolve("a/build/exported"))
        ProjectFiles.create(root.resolve(".hidden/project"))
        root
            .resolve("web/project.json")
            .createParentDirectories()
            .writeText("{\"name\": \"web\"}")
        val outside = temporary.resolve("links").createDirectories()
        val _ = runCatching { outside.resolve("first").createSymbolicLinkPointingTo(first) }

        assertEquals(listOf(first, nested), ProjectFolders.scan(root))
        assertFailsWith<IllegalArgumentException> { ProjectFolders.scan(root.resolve("missing")) }
    }

    @Test
    fun `a linked folder is scanned and keeps its own path`() {
        ProjectFiles.create(root.resolve("first"))
        val link = temporary.resolve("linked").createSymbolicLinkPointingTo(root)

        assertEquals(listOf(link.resolve("first")), ProjectFolders.scan(link))
        ProjectFiles.create(temporary.resolve("single"))
        assertEquals(listOf(temporary.resolve("single")), ProjectFolders.scan(temporary.resolve("single")))
    }

    private fun createEngine(name: String): Path {
        val engine = root.resolve(name)
        listOf(
            "build-logic/settings.gradle.kts",
            "gradlew",
            "gradlew.bat",
            "gradle/wrapper/gradle-wrapper.jar",
            "gradle/wrapper/gradle-wrapper.properties",
        ).forEach { engine.resolve(it).createParentDirectories().writeText("engine") }
        engine.resolve("gradlew").toFile().setExecutable(true)
        return engine
    }
}
