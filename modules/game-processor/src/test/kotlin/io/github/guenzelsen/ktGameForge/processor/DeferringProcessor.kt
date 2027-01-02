package io.github.guenzelsen.ktGameForge.processor

import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import com.google.devtools.ksp.processing.SymbolProcessorProvider
import com.google.devtools.ksp.symbol.KSAnnotated
import io.github.guenzelsen.ktGameForge.scene.GameBehavior

/** Another processor in the same build, which puts every behavior off to the next round. */
class DeferringProcessor : SymbolProcessorProvider {
    override fun create(environment: SymbolProcessorEnvironment) =
        object : SymbolProcessor {
            override fun process(resolver: Resolver): List<KSAnnotated> = resolver.getSymbolsWithAnnotation(GameBehavior::class.java.name).toList()
        }
}
