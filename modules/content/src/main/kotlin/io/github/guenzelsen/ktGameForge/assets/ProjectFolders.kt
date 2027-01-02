package io.github.guenzelsen.ktGameForge.assets

import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.text.Normalizer
import kotlin.io.path.name

/** Creates and finds project folders for the project overview. */
object ProjectFolders {
    private const val HOME_PREFIX = "~"
    private const val SCAN_DEPTH = 6
    private const val HIDDEN_PREFIX = "."
    private val SKIPPED_FOLDERS = setOf("build", "node_modules")
    private val ACCENTS = Regex("\\p{M}+")
    private val NOT_IN_NAME = Regex("[^a-z0-9]+")

    /** Reads a typed path, where `~` stands for the user's home folder. */
    fun path(text: String): Path {
        val typed = text.trim()
        require(typed.isNotEmpty()) { "Enter a folder" }
        val home = System.getProperty("user.home")
        val expanded =
            when {
                typed == HOME_PREFIX -> home
                typed.startsWith("$HOME_PREFIX/") || typed.startsWith("$HOME_PREFIX\\") -> home + typed.drop(HOME_PREFIX.length)
                else -> typed
            }
        return Path.of(expanded).toAbsolutePath().normalize()
    }

    /** The folder name for a game called [title]: lower case Latin letters and digits, joined by `-`. Empty if it has none. */
    fun folderName(title: String): String =
        Normalizer
            .normalize(title, Normalizer.Form.NFD)
            .replace(ACCENTS, "")
            .lowercase()
            .replace(NOT_IN_NAME, "-")
            .trim('-')

    /**
     * Creates a game called [title] in a new folder below [parent] and returns its project.
     *
     * @param engine the engine checkout for a game with its own Kotlin code, or null for a project without code.
     * @param template what the first level contains; the example also adds example code to a game with code.
     */
    fun create(
        parent: Path,
        title: String,
        engine: Path?,
        template: ProjectTemplate = ProjectTemplate.EMPTY,
    ): Project {
        val name = folderName(title)
        require(name.isNotEmpty()) { "The name needs a letter from A to Z or a digit" }
        val folder = parent.resolve(name)
        val existed = Files.exists(folder)
        require(!existed || isEmptyFolder(folder)) { "$folder already exists and is not empty" }
        Files.createDirectories(folder)
        try {
            val projectRoot =
                if (engine == null) {
                    folder
                } else {
                    GameTemplate.write(folder, name, title.trim(), engine)
                    folder.resolve(GameRepository.PROJECT_DIRECTORY)
                }
            val project = ProjectFiles.create(projectRoot)
            project.retitle(title.trim())
            if (template == ProjectTemplate.EXAMPLE) {
                ExampleTemplate.writeLevel(project, withCode = engine != null)
                if (engine != null) ExampleTemplate.writeCode(folder)
            }
            return project
        } catch (error: Exception) {
            // The folder was empty before, so everything in it comes from this attempt.
            folder.toFile().listFiles()?.forEach { it.deleteRecursively() }
            if (!existed) Files.deleteIfExists(folder)
            throw error
        }
    }

    /** Opens the project in [path], which may also be its project.json or the repository of a game with code. */
    fun existing(path: Path): Project {
        val inRepository = path.resolve(GameRepository.PROJECT_DIRECTORY)
        val isRepository = !hasDocument(path) && hasDocument(inRepository)
        return ProjectFiles.open(if (isRepository) inRepository else path)
    }

    /**
     * Lists the readable projects in [folder] and its subfolders, a few levels deep. Hidden folders, build output and
     * links are skipped.
     */
    fun scan(folder: Path): List<Path> {
        require(Files.isDirectory(folder)) { "$folder is not a folder" }
        // Links inside the folder are not followed, but the folder itself may be one.
        val start = folder.toRealPath()
        val found = mutableListOf<Path>()
        val visitor =
            object : SimpleFileVisitor<Path>() {
                override fun preVisitDirectory(
                    directory: Path,
                    attributes: BasicFileAttributes,
                ): FileVisitResult {
                    if (directory != start && (directory.name.startsWith(HIDDEN_PREFIX) || directory.name in SKIPPED_FOLDERS)) {
                        return FileVisitResult.SKIP_SUBTREE
                    }
                    // Other tools also use the name project.json, so the document must be readable as a project.
                    if (!hasDocument(directory) || runCatching { ProjectFiles.open(directory) }.isFailure) {
                        return FileVisitResult.CONTINUE
                    }
                    found.add(folder.resolve(start.relativize(directory)).normalize())
                    return FileVisitResult.SKIP_SUBTREE
                }

                /** An unreadable folder does not end the search. */
                override fun visitFileFailed(
                    file: Path,
                    error: IOException,
                ) = FileVisitResult.CONTINUE

                override fun postVisitDirectory(
                    directory: Path,
                    error: IOException?,
                ) = FileVisitResult.CONTINUE
            }
        Files.walkFileTree(start, emptySet(), SCAN_DEPTH, visitor)
        return found.sorted()
    }

    private fun hasDocument(folder: Path) = Files.isRegularFile(folder.resolve(ProjectFiles.FILE_NAME))

    private fun isEmptyFolder(folder: Path) = Files.isDirectory(folder) && Files.list(folder).use { it.findAny().isEmpty }
}
