package io.github.guenzelsen.ktGameForge.architecture

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.extension
import kotlin.io.path.readLines
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Enforces the layering of `docs/ARCHITECTURE.md` on the package dependency graph of `src/main`.
 *
 * [ALLOWED] is the target design: each unit lists the units it may import. Systems may only reach another
 * system through its `api`/`port` unit, and adapters are only wired by `core` and `diagnostics`.
 * [KNOWN_VIOLATIONS] is a ratchet of rule breaks that still exist during the refactor; a new violation fails
 * the test, and so does an entry that has been fixed, so the list can only shrink.
 */
class ArchitectureTest {
    @Test
    fun `package dependencies follow the layering rules`() {
        val violations = collectEdges().filterNot { it in allowedEdges() }.toSet()
        assertEquals(emptySet(), violations - KNOWN_VIOLATIONS, "New layering violations; fix the dependency instead of allowing it")
        assertEquals(emptySet(), KNOWN_VIOLATIONS - violations, "Violations that are fixed; remove them from KNOWN_VIOLATIONS")
    }

    @Test
    fun `every source unit is covered by a rule`() {
        val units = collectEdges().flatMap { listOf(it.from, it.to) }.toSet()
        assertEquals(emptySet(), units - ALLOWED.keys, "Add these units to ALLOWED")
        assertTrue(ALLOWED.values.flatten().all { it in ALLOWED.keys }, "ALLOWED mentions an unknown unit")
    }

    private fun allowedEdges(): Set<Edge> =
        ALLOWED
            .flatMap { (from, targets) ->
                if (from in UNRESTRICTED) ALLOWED.keys.map { Edge(from, it) } else targets.map { Edge(from, it) }
            }.toSet()

    private fun collectEdges(): Set<Edge> {
        val edges = mutableSetOf<Edge>()
        sourceRoots().forEach { engineRoot ->
            Files.walk(engineRoot).use { paths ->
                paths.filter { it.extension == KOTLIN_EXTENSION }.forEach { file ->
                    val from = unitOf(engineRoot.relativize(file.parent).toList().map(Path::toString))
                    file.readLines().mapNotNull(IMPORT::matchEntire).forEach { match ->
                        val packageSegments =
                            match.groupValues[1]
                                .trim()
                                .split('.')
                                .takeWhile { it.first().isLowerCase() }
                        if (packageSegments.isNotEmpty()) {
                            val to = unitOf(packageSegments)
                            if (to != from) edges += Edge(from, to)
                        }
                    }
                }
            }
        }
        return edges
    }

    /** The engine package directory of the application and of every module under `modules/`. */
    private fun sourceRoots(): List<Path> {
        val modules = Files.list(Path.of(MODULES_ROOT)).use { it.toList() }
        return (listOf(Path.of(SOURCE_ROOT)) + modules.map { it.resolve(SOURCE_ROOT) })
            .map { it.resolve(ENGINE_PACKAGE_PATH) }
            .filter(Files::isDirectory)
    }

    /** Maps a package path to the unit the rules talk about: a top-level package or its api/port/backend subpackage. */
    private fun unitOf(segments: List<String>): String {
        val first = segments.firstOrNull() ?: return ROOT
        val second = segments.getOrNull(1)
        return if (second != null && second in SUBUNITS) "$first.$second" else first
    }

    private data class Edge(
        val from: String,
        val to: String,
    )

    private companion object {
        const val SOURCE_ROOT = "src/main/kotlin"
        const val MODULES_ROOT = "modules"
        const val ENGINE_PACKAGE_PATH = "io/github/guenzelsen/ktGameForge"
        const val KOTLIN_EXTENSION = "kt"
        const val ROOT = "root"
        val IMPORT = Regex("""import io\.github\.guenzelsen\.ktGameForge\.(.+)""")
        val SUBUNITS = setOf("api", "port", "resource", "opengl", "vulkan", "glfw")
        val UNRESTRICTED = setOf("core", "diagnostics")

        val ALLOWED: Map<String, List<String>> =
            mapOf(
                "kernel" to listOf(),
                "math" to listOf(),
                "animation" to listOf(),
                "graphics.resource" to listOf("math"),
                "graphics.port" to listOf("graphics.resource", "math", "kernel"),
                "scene" to listOf("kernel", "input.api", "math", "animation", "graphics.resource", "graphics.port"),
                "io" to listOf("animation", "graphics.resource"),
                "data" to listOf("graphics.resource"),
                "document" to listOf("animation", "scene", "io", "kernel"),
                "assets" to listOf("animation", "scene", "document", "io", "data", "graphics.resource", "math"),
                "persistence" to listOf("scene", "document", "assets", "io", "math", "kernel"),
                "physics.api" to listOf("math", "scene"),
                "physics" to listOf("physics.api", "scene", "math", "kernel"),
                "platform.api" to listOf(),
                "platform.glfw" to listOf(),
                "input.api" to listOf("math"),
                "input" to listOf("input.api", "math", "platform.api"),
                "audio.api" to listOf("math"),
                "audio" to listOf("audio.api", "math"),
                "graphics" to listOf("graphics.port", "graphics.resource", "math"),
                "graphics.opengl" to listOf("graphics", "graphics.port", "graphics.resource", "math", "platform.api", "platform.glfw", "data"),
                "graphics.vulkan" to listOf("graphics", "graphics.port", "graphics.resource", "math", "platform.api", "platform.glfw", "data"),
                "gui" to
                    listOf(
                        "kernel",
                        "scene",
                        "animation",
                        "persistence",
                        "document",
                        "assets",
                        "io",
                        "data",
                        "graphics.port",
                        "graphics.resource",
                        "math",
                        "input.api",
                        "physics.api",
                        "audio.api",
                    ),
                "controls" to listOf("kernel", "scene", "math", "input.api", "physics.api", "audio.api"),
                "gameplay.api" to listOf(),
                "gameplay" to listOf("gameplay.api", "kernel", "scene", "animation", "math", "physics.api", "audio.api", "gui"),
                "processor" to listOf("kernel", "scene", "input.api"),
                "testing" to listOf("audio.api", "platform.api", "input.api", "graphics.resource", "math", "io"),
                "diagnostics" to listOf(),
                "core" to listOf(),
            )

        /** Rule breaks that still exist; the target is empty, so every layering rule is enforced. */
        val KNOWN_VIOLATIONS: Set<Edge> = emptySet()
    }
}
