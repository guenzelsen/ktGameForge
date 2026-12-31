package io.github.guenzelsen.ktGameForge.gui

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/** Finds an installed TrueType font for the UI, so that the engine ships none. */
internal object SystemFont {
    private const val DEFAULT_WINDOWS_DIRECTORY = "C:\\Windows"

    private const val TRUE_TYPE_SUFFIX = ".ttf"
    private val FONTCONFIG_QUERY = listOf("fc-match", "--format=%{file}", "sans-serif:fontformat=TrueType")

    private val LINUX_FONTS =
        listOf(
            "/usr/share/fonts/noto/NotoSans-Regular.ttf",
            "/usr/share/fonts/truetype/noto/NotoSans-Regular.ttf",
            "/usr/share/fonts/google-noto/NotoSans-Regular.ttf",
            "/usr/share/fonts/TTF/DejaVuSans.ttf",
            "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
            "/usr/share/fonts/dejavu-sans-fonts/DejaVuSans.ttf",
            "/usr/share/fonts/liberation/LiberationSans-Regular.ttf",
            "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf",
        )
    private val MAC_FONTS =
        listOf(
            "/System/Library/Fonts/Supplemental/Arial.ttf",
            "/System/Library/Fonts/Geneva.ttf",
        )
    private val WINDOWS_FONTS = listOf("segoeui.ttf", "arial.ttf")

    /** Font files to try on the operating system [osName], most preferred first. */
    fun candidates(
        osName: String = System.getProperty("os.name"),
        windowsDirectory: String? = System.getenv("WINDIR"),
    ): List<Path> =
        when {
            osName.startsWith("Windows") ->
                WINDOWS_FONTS.map { Path.of(windowsDirectory ?: DEFAULT_WINDOWS_DIRECTORY, "Fonts", it) }
            osName.startsWith("Mac") -> MAC_FONTS.map(Path::of)
            else -> LINUX_FONTS.map(Path::of)
        }

    /** The first of [candidates] that is a readable file, else the [fallback] one if that is a readable TrueType file. */
    fun find(
        candidates: List<Path> = candidates(),
        fallback: () -> Path? = ::askFontconfig,
    ): Path? =
        candidates.firstOrNull(::isUsable)
            ?: fallback()?.takeIf { it.toString().endsWith(TRUE_TYPE_SUFFIX, ignoreCase = true) && isUsable(it) }

    private fun isUsable(file: Path) = Files.isRegularFile(file) && Files.isReadable(file)

    /** The default sans-serif font of fontconfig, for Linux distributions with other font paths. Null without fontconfig. */
    private fun askFontconfig(): Path? =
        try {
            val process =
                ProcessBuilder(FONTCONFIG_QUERY)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start()
            val file = process.inputStream.bufferedReader().use { it.readText() }
            if (process.waitFor() == 0 && file.isNotBlank()) Path.of(file) else null
        } catch (_: IOException) {
            null
        }
}
