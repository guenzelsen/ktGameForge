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
        val types =
            resolver
                .getSymbolsWithAnnotation(GameSystem::class.java.name)
                .filterIsInstance<KSClassDeclaration>()
                .distinct()
                .toList()
        val systems = types.filter { rules.canCreate(it, EngineSystem::class.java.name, CONSTRUCTORS) }.associateBy(::nameOf)
        // Rules may name a system that is invalid itself, which is reported already.
        val order = SystemOrder(predecessors(systems, types.mapNotNull { it.qualifiedName?.asString() }.toSet()))
        if (order.circle.isNotEmpty()) {
            val path = order.circle.joinToString(" -> ") { nameOf(it) }
            rules.report("These systems must each run after the next one, which is a circle: $path", systems.getValue(order.circle.first()))
        }
        return order.sorted.map { name ->
            val type = systems.getValue(name)
            val takesScene =
                type.primaryConstructor
                    ?.parameters
                    .orEmpty()
                    .isNotEmpty()
            SystemModel(name, takesScene, type.containingFile)
        }
    }

    /** For each of [systems] those that run before it, reporting rules that name a class outside [annotated]. */
    private fun predecessors(
        systems: Map<String, KSClassDeclaration>,
        annotated: Set<String>,
    ): Map<String, Set<String>> {
        val predecessors = systems.mapValues { mutableSetOf<String>() }
        systems.forEach { (name, type) ->
            val values = checkNotNull(AnnotationValues.of(type, GameSystem::class))

            fun targets(argument: String) =
                values.classNames(argument).filter { target ->
                    if (target !in annotated) rules.report("'${nameOf(target)}' in '$argument' is not a @GameSystem of this game", type)
                    target in systems
                }
            predecessors.getValue(name).addAll(targets(GameSystem::after.name))
            targets(GameSystem::before.name).forEach { predecessors.getValue(it).add(name) }
        }
        return predecessors
    }

    private fun nameOf(type: KSClassDeclaration) = checkNotNull(type.qualifiedName).asString()

    private fun nameOf(className: String) = className.substringAfterLast('.')

    private companion object {
        val CONSTRUCTORS = setOf(listOf(Scene::class.java.name), emptyList())
    }
}
