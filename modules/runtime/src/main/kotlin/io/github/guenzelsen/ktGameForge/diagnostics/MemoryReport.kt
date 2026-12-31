package io.github.guenzelsen.ktGameForge.diagnostics

import java.nio.file.Files
import java.nio.file.Path

/** Reports JVM heap use and, on Linux, the process resident set size. */
object MemoryReport {
    private val PROCESS_STATUS = Path.of("/proc/self/status")
    private const val RESIDENT_SET_FIELD = "VmRSS:"
    private const val BYTES_PER_KIB = 1024.0
    private const val BYTES_PER_MIB = BYTES_PER_KIB * BYTES_PER_KIB

    /** Resident set size in MiB, or null when the platform does not expose `/proc/self/status`. */
    fun residentMebibytes(): Double? =
        runCatching {
            Files
                .readAllLines(PROCESS_STATUS)
                .firstOrNull { it.startsWith(RESIDENT_SET_FIELD) }
                ?.substringAfter(':')
                ?.trim()
                ?.substringBefore(' ')
                ?.toLong()
                ?.let { it / BYTES_PER_KIB }
        }.getOrNull()

    /** One-line summary for smoke-test output. */
    fun current(): String {
        val runtime = Runtime.getRuntime()
        val heap = (runtime.totalMemory() - runtime.freeMemory()) / BYTES_PER_MIB
        val resident = residentMebibytes()?.let { ", process RSS %.1f MiB".format(it) } ?: ", process RSS unavailable"
        return "Memory: JVM heap used %.1f MiB%s".format(heap, resident)
    }
}
