package io.github.guenzelsen.ktGameForge.processor

import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSDeclaration
import io.github.guenzelsen.ktGameForge.scene.GameModule

/**
 * Generates one [GameModule] from all annotations in a game's code, and the service file through which the engine finds
 * it. Mistakes are reported at the annotated code and fail the build. The module lists everything, so it is written once,
 * in the first round that has annotated code and in which all of it resolves.
 */
class GameProcessor(
    private val codeGenerator: CodeGenerator,
    private val logger: KSPLogger,
    private val game: String,
) : SymbolProcessor {
    private var done = false
    private var unresolved = emptyList<KSAnnotated>()

    override fun process(resolver: Resolver): List<KSAnnotated> {
        val annotated = AnnotatedSymbols(resolver)
        if (done) {
            // KSP also returns code that other processors deferred, which is in the module already.
            val newFiles = resolver.getNewFiles().toSet()
            annotated.all.filter { (it as? KSDeclaration)?.containingFile in newFiles }.forEach { logger.error("This code was generated too late to be found; generate it without the annotation and register it by hand in KtGameForge.run", it) }
            return emptyList()
        }
        // Another processor may still generate what is missing.
        unresolved = annotated.unresolved()
        if (unresolved.isNotEmpty()) return annotated.all
        val behaviors = BehaviorReader(resolver, logger).read()
        val systems = SystemReader(resolver, logger).read()
        val actions = InputReader(resolver, logger, game).read()
        if (behaviors.isEmpty() && systems.isEmpty() && actions.isEmpty()) return emptyList()
        done = true

        val source = GameModuleSource(game, behaviors, systems, actions)
        // Any change can affect the module, because it lists every annotated class.
        val files =
            buildList {
                behaviors.mapTo(this) { it.file }
                systems.mapTo(this) { it.file }
                actions.mapTo(this) { it.file }
            }.filterNotNull().distinct()
        val dependencies = Dependencies(aggregating = true, *files.toTypedArray())
        codeGenerator
            .createNewFile(dependencies, GameModuleSource.PACKAGE, source.className)
            .bufferedWriter()
            .use { it.write(source.text()) }
        codeGenerator
            .createNewFileByPath(dependencies, "META-INF/services/${GameModule::class.java.name}", extensionName = "")
            .bufferedWriter()
            .use { it.write("${GameModuleSource.PACKAGE}.${source.className}\n") }
        return emptyList()
    }

    /**
     * Fails the build when something never resolved. The compiler would report it too, but after a successful run without
     * a module KSP would hand the next incremental run only the changed files, and the module would lack all others.
     */
    override fun finish() = unresolved.forEach { logger.error("This code or its annotation uses something that does not exist or has the wrong type", it) }
}
