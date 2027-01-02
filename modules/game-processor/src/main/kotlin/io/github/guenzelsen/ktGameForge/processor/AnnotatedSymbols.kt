package io.github.guenzelsen.ktGameForge.processor

import com.google.devtools.ksp.getAllSuperTypes
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSPropertyDeclaration
import io.github.guenzelsen.ktGameForge.input.api.Binding
import io.github.guenzelsen.ktGameForge.input.api.GameInput
import io.github.guenzelsen.ktGameForge.scene.GameBehavior
import io.github.guenzelsen.ktGameForge.scene.GameSystem
import io.github.guenzelsen.ktGameForge.scene.Setting

/** Everything annotated that is new in this processing round or was deferred to it. */
internal class AnnotatedSymbols(
    resolver: Resolver,
) {
    val all: List<KSAnnotated> =
        ANNOTATIONS
            .flatMap { resolver.getSymbolsWithAnnotation(it.java.name) }
            .distinct()

    /** Those with a type or an annotation argument that the checks need and that does not exist, or not yet. */
    fun unresolved(): List<KSAnnotated> =
        all.filter { symbol ->
            hasInvalidArguments(symbol) ||
                when (symbol) {
                    is KSClassDeclaration -> isUnresolved(symbol)
                    is KSPropertyDeclaration -> isUnresolved(symbol)
                    else -> false
                }
        }

    private fun isUnresolved(type: KSClassDeclaration): Boolean {
        val parameters = type.primaryConstructor?.parameters.orEmpty()
        return type.getAllSuperTypes().any { it.isError } ||
            parameters.any { it.type.resolve().isError } ||
            // Overrides of settings are settings too. Annotated properties are checked as symbols of their own.
            type.getAllProperties().any {
                isUnresolved(it) && AnnotationValues.of(it, Setting::class) == null && SettingOverrides.annotation(it, type) != null
            }
    }

    private fun isUnresolved(property: KSPropertyDeclaration) = property.type.resolve().isError

    private fun hasInvalidArguments(symbol: KSAnnotated): Boolean {
        val bindings = if (symbol is KSClassDeclaration) InputReader.entries(symbol).map { AnnotationValues.of(it, Binding::class) } else emptySequence()
        return (ANNOTATIONS.asSequence().map { AnnotationValues.of(symbol, it) } + bindings).filterNotNull().any { !it.areValid() }
    }

    private companion object {
        val ANNOTATIONS = listOf(GameBehavior::class, Setting::class, GameSystem::class, GameInput::class)
    }
}
