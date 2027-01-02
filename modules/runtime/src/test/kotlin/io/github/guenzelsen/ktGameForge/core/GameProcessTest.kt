package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.assets.GameRepository
import org.junit.jupiter.api.condition.DisabledOnOs
import org.junit.jupiter.api.condition.OS
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Uses shell scripts in place of the Gradle wrapper. */
@DisabledOnOs(OS.WINDOWS)
class GameProcessTest {
    @TempDir
    lateinit var directory: Path

    private val logs get() = directory.resolve("logs")

    @Test
    fun `the editor is ready once it says so`() {
        val process = start("echo \"$@\"; echo '${GameProcess.EDITOR_READY}'; exec sleep 30")
        try {
            waitUntil(process) { process.editorReady }

            assertTrue(process.running)
            assertTrue("editor -PgameProject=$directory" in process.log.readText())
        } finally {
            process.cancel()
        }
        waitUntil(process) { !process.running }
    }

    @Test
    fun `a failed build shows the end of its output`() {
        val process = start("for i in $(seq 100); do echo \"line \$i\"; done; echo '> Task :compileKotlin FAILED'; echo 'e: Main.kt does not compile'; exit 1")
        waitUntil(process) { !process.running }
        process.poll()

        assertTrue(process.failed)
        assertFalse(process.editorReady)
        assertEquals("e: Main.kt does not compile", process.lastLine)
        assertFalse("line 10\n" in process.tail)
        assertTrue("line 100\ne: Main.kt" in process.tail)
    }

    @Test
    fun `a deleted log does not stop the reading`() {
        val marker = directory.resolve("deleted")
        val process = start("while [ ! -e '$marker' ]; do sleep 0.01; done; echo late; exit 1")
        Files.delete(process.log)
        marker.writeText("")
        waitUntil(process) { !process.running }
        process.poll()

        assertEquals("late", process.lastLine)
    }

    @Test
    fun `only a java home with a launcher is passed on`() {
        val home = directory.resolve("runtime").createDirectories()
        assertNull(GameProcess.usableJavaHome(home))

        home
            .resolve("bin")
            .createDirectories()
            .resolve("java")
            .writeText("")
        assertEquals(home, GameProcess.usableJavaHome(home))
    }

    @Test
    fun `old logs are deleted`() {
        logs.createDirectories()
        repeat(20) { logs.resolve("old-$it.log").writeText("") }
        val process = start("exit 0")
        waitUntil(process) { !process.running }

        assertFalse(process.failed)
        assertEquals(10, Files.list(logs).use { it.count() })
    }

    private fun start(script: String): GameProcess {
        val repository = GameRepository(directory, directory.resolve("gradlew"))
        repository.wrapper.writeText("#!/bin/sh\n$script\n")
        repository.wrapper.toFile().setExecutable(true)
        return GameProcess(repository, directory, GameTask.EDITOR, logs)
    }

    private fun waitUntil(
        process: GameProcess,
        condition: () -> Boolean,
    ) {
        val deadline = System.nanoTime() + 10_000_000_000L
        while (!condition()) {
            check(System.nanoTime() < deadline) { "Timed out, output: ${process.tail}" }
            Thread.sleep(10)
            process.poll()
        }
    }
}
