package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.assets.ProjectFiles
import io.github.guenzelsen.ktGameForge.core.annotated.AnnotatedExport
import io.github.guenzelsen.ktGameForge.persistence.ProjectExports
import io.github.guenzelsen.ktGameForge.scene.Behavior
import io.github.guenzelsen.ktGameForge.scene.BehaviorTypes
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertTrue

class KtGameForgeTest {
    @TempDir
    lateinit var temporary: Path

    private class ExportedBehavior(
        config: ComponentFile,
    ) : Behavior(config)

    @Test
    fun `export accepts a scene that names a behavior of the game`() = assertExports(OWN_BEHAVIOR) { arguments -> KtGameForge.run(arguments) { behavior(OWN_BEHAVIOR, ::ExportedBehavior) } }

    @Test
    fun `export finds an annotated behavior without any registration`() = assertExports(AnnotatedExport.NAME) { KtGameForge.run(it) }

    private fun assertExports(
        behavior: String,
        export: (Array<String>) -> Unit,
    ) {
        val source = ProjectExports.export(ProjectFiles.open(Path.of(SAMPLE_PROJECT)), temporary.resolve("source"))
        val renamed =
            Files.walk(source).use { paths ->
                paths
                    .filter { it.name.endsWith(SCENE_SUFFIX) && "\"${BehaviorTypes.MOVING_PLATFORM}\"" in it.readText() }
                    .toList()
                    .onEach { it.writeText(it.readText().replace("\"${BehaviorTypes.MOVING_PLATFORM}\"", "\"$behavior\"")) }
            }
        assertTrue(renamed.isNotEmpty())
        val target = temporary.resolve("exported")

        export(arrayOf("--project=$source", "--export-project=$target"))

        assertTrue(Files.walk(target).use { paths -> paths.anyMatch { it.name.endsWith(SCENE_SUFFIX) && behavior in it.readText() } })
    }

    private companion object {
        const val SAMPLE_PROJECT = "samples/linked-rooms"
        const val SCENE_SUFFIX = ".scene.json"
        const val OWN_BEHAVIOR = "exportedBehavior"
    }
}
