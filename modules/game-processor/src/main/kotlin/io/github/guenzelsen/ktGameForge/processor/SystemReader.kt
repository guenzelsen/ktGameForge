package io.github.guenzelsen.ktGameForge.processor

import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.symbol.KSClassDeclaration
import io.github.guenzelsen.ktGameForge.kernel.EngineSystem
import io.github.guenzelsen.ktGameForge.scene.GameSystem
import io.github.guenzelsen.ktGameForge.scene.Scene

/** Reads and checks the classes marked with [GameSystem]. */
internal class SystemReader(
    private val resolver: Resolver,
    logger: KSPLogger,
) {
    private val rules = ClassRules(resolver, logger)

    /** The valid systems in the order they run; every problem found is logged. */
    fun read(): List<SystemModel> {
        val classesByOrder = mutableMapOf<Int, KSClassDeclaration>()
        return resolver
            .getSymbolsWithAnnotation(GameSystem::class.java.name)
            .filterIsInstance<KSClassDeclaration>()
            .distinct()
            .sortedBy { it.qualifiedName?.asString() }
            .mapNotNull { type ->
                if (!rules.canCreate(type, EngineSystem::class.java.name, CONSTRUCTORS)) return@mapNotNull null
                val order = checkNotNull(AnnotationValues.of(type, GameSystem::class)).number(GameSystem::order.name)
                val other = classesByOrder.putIfAbsent(order, type)
                if (other != null) {
                    rules.report("The system order $order is already used by '${other.simpleName.asString()}'", type)
                    return@mapNotNull null
                }
                val takesScene =
                    type.primaryConstructor
                        ?.parameters
                        .orEmpty()
                        .isNotEmpty()
                SystemModel(order, checkNotNull(type.qualifiedName).asString(), takesScene, type.containingFile)
            }.sortedBy { it.order }
            .toList()
    }

    private companion object {
        val CONSTRUCTORS = setOf(listOf(Scene::class.java.name), emptyList())
    }
}
