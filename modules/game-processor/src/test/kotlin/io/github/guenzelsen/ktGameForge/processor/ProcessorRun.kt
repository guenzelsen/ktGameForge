package io.github.guenzelsen.ktGameForge.processor

import com.google.devtools.ksp.impl.KotlinSymbolProcessing
import com.google.devtools.ksp.processing.KSPJvmConfig
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.SymbolProcessorProvider
import com.google.devtools.ksp.symbol.KSDeclaration
import com.google.devtools.ksp.symbol.KSNode
import java.io.File
import java.nio.file.Files
import java.nio.file.Path

/**
 * Runs the processor inside [directory] on [sources] by file name, which have the engine's annotations and types
 * imported. With [changed] it runs incrementally, after an earlier run in the same directory, for the files named there.
 */
class ProcessorRun(
    directory: Path,
    sources: Map<String, String>,
    game: String = "my-game",
    otherProcessors: List<SymbolProcessorProvider> = emptyList(),
    changed: Set<String>? = null,
) {
    constructor(
        directory: Path,
        source: String,
        game: String = "my-game",
        otherProcessors: List<SymbolProcessorProvider> = emptyList(),
    ) : this(directory, mapOf("Game.kt" to source), game, otherProcessors)

    /** The messages of all errors that would fail the build. */
    val errors = mutableListOf<String>()

    /** Where each of the [errors] was reported, as the name of the declaration. */
    val places = mutableListOf<String?>()

    /** Generated files by name. */
    val files: Map<String, String>

    init {
        val sourceDirectory = Files.createDirectories(directory.resolve("source"))
        sources.forEach { (name, source) -> Files.writeString(sourceDirectory.resolve(name), IMPORTS + source) }
        val output = directory.resolve("output").toFile()
        val config =
            KSPJvmConfig
                .Builder()
                .apply {
                    moduleName = "test"
                    jvmTarget = "25"
                    languageVersion = "2.5"
                    apiVersion = "2.5"
                    jdkHome = File(System.getProperty("java.home"))
                    sourceRoots = listOf(sourceDirectory.toFile())
                    incremental = changed != null
                    modifiedSources = changed.orEmpty().map { sourceDirectory.resolve(it).toFile() }
                    libraries = System.getProperty("java.class.path").split(File.pathSeparator).map(::File)
                    projectBaseDir = directory.toFile()
                    outputBaseDir = output
                    cachesDir = directory.resolve("caches").toFile()
                    classOutputDir = output.resolve("classes")
                    javaOutputDir = output.resolve("java")
                    kotlinOutputDir = output.resolve("kotlin")
                    resourceOutputDir = output.resolve("resources")
                    processorOptions = mapOf(GameProcessorProvider.GAME_NAME_OPTION to game)
                }.build()
        KotlinSymbolProcessing(config, listOf(GameProcessorProvider()) + otherProcessors, Logger()).execute()
        files = output.walkTopDown().filter(File::isFile).associate { it.name to it.readText() }
    }

    /** The generated module. */
    val module: String get() = files.entries.single { it.key.endsWith("GameModule.kt") }.value

    private inner class Logger : KSPLogger {
        override fun error(
            message: String,
            symbol: KSNode?,
        ) {
            errors += message
            places += (symbol as? KSDeclaration)?.simpleName?.asString()
        }

        override fun exception(e: Throwable) = throw e

        override fun info(
            message: String,
            symbol: KSNode?,
        ) = Unit

        override fun logging(
            message: String,
            symbol: KSNode?,
        ) = Unit

        override fun warn(
            message: String,
            symbol: KSNode?,
        ) = Unit
    }

    private companion object {
        const val IMPORTS =
            """
            import io.github.guenzelsen.ktGameForge.input.api.*
            import io.github.guenzelsen.ktGameForge.kernel.*
            import io.github.guenzelsen.ktGameForge.scene.*

            """.trimIndent()
    }
}
