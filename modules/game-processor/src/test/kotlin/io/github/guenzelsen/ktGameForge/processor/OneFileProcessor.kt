package io.github.guenzelsen.ktGameForge.processor

import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import com.google.devtools.ksp.processing.SymbolProcessorProvider
import com.google.devtools.ksp.symbol.KSAnnotated

/** Another processor in the same build, which generates a file with [source] in the first round. */
class OneFileProcessor(
    private val source: String,
) : SymbolProcessorProvider {
    override fun create(environment: SymbolProcessorEnvironment) =
        object : SymbolProcessor {
            private var done = false

            override fun process(resolver: Resolver): List<KSAnnotated> {
                if (!done) {
                    environment.codeGenerator
                        .createNewFile(Dependencies(aggregating = false), "", "Other")
                        .bufferedWriter()
                        .use { it.write("import io.github.guenzelsen.ktGameForge.scene.*\n$source") }
                }
                done = true
                return emptyList()
            }
        }
}
