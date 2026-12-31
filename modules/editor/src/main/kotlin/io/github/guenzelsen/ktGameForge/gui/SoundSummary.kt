package io.github.guenzelsen.ktGameForge.gui

import io.github.guenzelsen.ktGameForge.io.AudioFiles
import io.github.guenzelsen.ktGameForge.io.AudioInfo
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime

/** Describes the selected sound file. Inspecting reads the whole file, so it happens only when the file changes. */
class SoundSummary(
    private val inspect: (Path) -> AudioInfo = AudioFiles::inspect,
) {
    private data class Stamp(
        val file: Path,
        val modified: FileTime,
        val size: Long,
    )

    private var stamp: Stamp? = null
    private var text = ""

    /** Length, layout and sample rate of [file], or why it cannot be read. Cheap enough to call every frame. */
    fun describe(file: Path): String {
        if (!Files.isRegularFile(file)) return "Sound file is missing: ${file.fileName}"
        return try {
            val current = Stamp(file, Files.getLastModifiedTime(file), Files.size(file))
            if (current != stamp) {
                text = summarize(file)
                stamp = current
            }
            text
        } catch (error: java.io.IOException) {
            error.message ?: UNREADABLE
        }
    }

    private fun summarize(file: Path): String =
        try {
            val info = inspect(file)
            val layout = if (info.channels == 1) "mono" else "stereo"
            "%.1f s, %s, %d Hz".format(info.seconds, layout, info.sampleRate)
        } catch (error: Exception) {
            error.message ?: UNREADABLE
        }

    private companion object {
        const val UNREADABLE = "Unreadable sound"
    }
}
