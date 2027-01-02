package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.assets.GameRepository
import java.io.ByteArrayOutputStream
import java.nio.channels.Channels
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.name

/**
 * Builds and runs a game with its own code through its Gradle wrapper. The output goes to a file instead of a pipe, so the
 * started program keeps running after this one ends.
 */
class GameProcess(
    repository: GameRepository,
    projectRoot: Path,
    val task: GameTask,
    logsDirectory: Path,
) : AutoCloseable {
    companion object {
        /** Printed by the editor once its first frame is on screen. */
        const val EDITOR_READY = "KtGameForge editor is ready"
        private const val PROJECT_PROPERTY = "-PgameProject="
        private const val PLAIN_OUTPUT = "--console=plain"
        private const val JAVA_HOME = "JAVA_HOME"

        /** Gradle and the native libraries always cause some of these. */
        private const val JVM_WARNING = "WARNING:"
        private const val TASK_PROGRESS = "> Task "
        private const val LOG_SUFFIX = ".log"
        private const val KEPT_LOGS = 10
        private const val TAIL_LINES = 60
        private const val LINE_END = '\n'.code
        private val JAVA_LAUNCHERS = listOf("bin/java", "bin/java.exe")

        /** [home] if the Gradle wrapper can use it. The runtime of a packaged app has no launcher, which the wrapper rejects. */
        internal fun usableJavaHome(home: Path): Path? = home.takeIf { JAVA_LAUNCHERS.any { launcher -> Files.isRegularFile(home.resolve(launcher)) } }
    }

    /** The complete output. */
    val log: Path = createLog(logsDirectory, "${repository.root.name}-${task.taskName}-")
    private val process =
        ProcessBuilder(repository.wrapper.toString(), task.taskName, "$PROJECT_PROPERTY$projectRoot", PLAIN_OUTPUT)
            .directory(repository.root.toFile())
            .redirectErrorStream(true)
            .redirectOutput(log.toFile())
            // The wrapper needs a Java runtime, which an IDE may run this program with but not put on the path.
            .apply { usableJavaHome(Path.of(System.getProperty("java.home")))?.let { environment().putIfAbsent(JAVA_HOME, it.toString()) } }
            .start()

    /** Stays open, as another engine may delete the log while the game still runs. */
    private val output = Channels.newInputStream(Files.newByteChannel(log))
    private val lines = ArrayDeque<String>()
    private val unfinishedLine = ByteArrayOutputStream()

    /** Whether the started editor has shown its first frame. */
    var editorReady = false
        private set

    val running: Boolean get() = process.isAlive

    /** Whether the process ended with an error. */
    val failed: Boolean get() = !process.isAlive && process.exitValue() != 0

    /** The latest line of output that says something about the build or the program. */
    val lastLine: String? get() = lines.lastOrNull { it.isNotBlank() && !it.startsWith(JVM_WARNING) }

    /** The end of the output without Gradle's progress, which would hide the reason of a failure. */
    val tail: String
        get() = lines.filterNot { it.isBlank() || it.startsWith(JVM_WARNING) || it.startsWith(TASK_PROGRESS) }.joinToString("\n")

    /** Reads the output written since the last call. */
    fun poll() {
        output.readAllBytes().forEach { byte ->
            if (byte.toInt() == LINE_END) {
                addLine(unfinishedLine.toString(Charsets.UTF_8).trimEnd())
                unfinishedLine.reset()
            } else {
                unfinishedLine.write(byte.toInt())
            }
        }
    }

    /** Stops reading the output; the process keeps running. */
    override fun close() = output.close()

    /** Ends the build and what it started. */
    fun cancel() {
        process.descendants().forEach { it.destroy() }
        process.destroy()
    }

    private fun addLine(line: String) {
        if (line == EDITOR_READY) editorReady = true
        lines.addLast(line)
        if (lines.size > TAIL_LINES) lines.removeFirst()
    }

    /** Creates a new log, as an earlier run may still write to its own, and deletes the oldest ones. */
    private fun createLog(
        directory: Path,
        prefix: String,
    ): Path {
        Files.createDirectories(directory)
        val logs = Files.list(directory).use { paths -> paths.filter { it.name.endsWith(LOG_SUFFIX) }.toList() }
        logs
            .sortedByDescending { Files.getLastModifiedTime(it) }
            .drop(KEPT_LOGS - 1)
            // Windows does not delete a log that is still in use.
            .forEach { old -> val _ = runCatching { Files.deleteIfExists(old) } }
        return Files.createTempFile(directory, prefix, LOG_SUFFIX)
    }
}
