package io.github.guenzelsen.ktGameForge.processor

import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.symbol.KSClassDeclaration
import io.github.guenzelsen.ktGameForge.scene.Behavior
import io.github.guenzelsen.ktGameForge.scene.BehaviorTypes
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.GameBehavior

/** Reads and checks the classes marked with [GameBehavior]. */
internal class BehaviorReader(
    private val resolver: Resolver,
    private val logger: KSPLogger,
) {
    private val rules = ClassRules(resolver, logger)
    private val settings = SettingReader(resolver, logger)

    /** The valid behaviors by name; every problem found is logged. */
    fun read(): List<BehaviorModel> {
        settings.checkAll()
        val classesByName = mutableMapOf<String, KSClassDeclaration>()
        return resolver
            .getSymbolsWithAnnotation(GameBehavior::class.java.name)
            .filterIsInstance<KSClassDeclaration>()
            .distinct()
            // Sorted, so a duplicate is always reported at the same class.
            .sortedBy { it.qualifiedName?.asString() }
            .mapNotNull { type ->
                val name = checkNotNull(AnnotationValues.of(type, GameBehavior::class)).text(GameBehavior::name.name)
                if (!rules.canCreate(type, Behavior::class.java.name, CONSTRUCTORS) || !isFree(name, type, classesByName)) return@mapNotNull null
                classesByName[name] = type
                BehaviorModel(name, checkNotNull(type.qualifiedName).asString(), settings.read(type), type.containingFile)
            }.sortedBy { it.name }
            .toList()
    }

    private fun isFree(
        name: String,
        type: KSClassDeclaration,
        taken: Map<String, KSClassDeclaration>,
    ): Boolean {
        val problem =
            when (name) {
                in BehaviorTypes.BUILT_IN -> "The behavior name '$name' is built into the engine"
                in taken -> "The behavior name '$name' is already used by '${taken.getValue(name).simpleName.asString()}'"
                else -> if (name.isBlank()) "A behavior needs a name" else return true
            }
        return rules.report(problem, type)
    }

    private companion object {
        val CONSTRUCTORS = setOf(listOf(ComponentFile::class.java.name))
    }
}
