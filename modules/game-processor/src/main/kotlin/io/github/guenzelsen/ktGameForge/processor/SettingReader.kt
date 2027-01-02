package io.github.guenzelsen.ktGameForge.processor

import com.google.devtools.ksp.getAllSuperTypes
import com.google.devtools.ksp.getDeclaredProperties
import com.google.devtools.ksp.isOpen
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSNode
import com.google.devtools.ksp.symbol.KSPropertyDeclaration
import com.google.devtools.ksp.symbol.Modifier
import io.github.guenzelsen.ktGameForge.scene.GameBehavior
import io.github.guenzelsen.ktGameForge.scene.Setting
import io.github.guenzelsen.ktGameForge.scene.SettingType

/** Reads and checks the properties marked with [Setting]. */
internal class SettingReader(
    private val resolver: Resolver,
    private val logger: KSPLogger,
) {
    /** Properties already reported, which every behavior that inherits them would report again. */
    private val reported = mutableSetOf<KSPropertyDeclaration>()

    /** Checks every annotated property, also those that no behavior has or that are hidden from the behaviors that do. */
    fun checkAll() =
        resolver
            .getSymbolsWithAnnotation(Setting::class.java.name)
            .filterIsInstance<KSPropertyDeclaration>()
            .distinct()
            .forEach { property ->
                val owner = property.parentDeclaration as? KSClassDeclaration
                // The settings of an open class count for the behaviors that extend it.
                if (owner == null || !owner.isOpen() && AnnotationValues.of(owner, GameBehavior::class) == null) {
                    report("@Setting needs a class with @GameBehavior", property, property)
                } else {
                    problem(property)?.let { report(it, property, property) }
                }
            }

    /** The settings of [behavior], including inherited ones and overrides of them. */
    fun read(behavior: KSClassDeclaration): List<SettingModel> {
        val names = mutableSetOf<String>()
        reportHidden(behavior)
        return behavior
            .getAllProperties()
            .mapNotNull { property ->
                val givenName = SettingOverrides.annotation(property, behavior)?.text(Setting::name.name) ?: return@mapNotNull null
                val problem = problem(property)
                if (problem != null) {
                    report(problem, property, at(property, behavior))
                    return@mapNotNull null
                }
                val propertyName = property.simpleName.asString()
                val setting = SettingModel(givenName.ifBlank { propertyName }, propertyName, checkNotNull(type(property)))
                if (names.add(setting.name)) return@mapNotNull setting
                report("'${behavior.simpleName.asString()}' has two settings named '${setting.name}'", property, at(property, behavior))
                null
            }.toList()
    }

    /** Reports settings of compiled base classes that [behavior] cannot see, so they are not among its properties. */
    private fun reportHidden(behavior: KSClassDeclaration) {
        val (hidden, visible) =
            behavior
                .getAllSuperTypes()
                .mapNotNull { ClassRules.declarationOf(it) as? KSClassDeclaration }
                .filter(SettingOverrides::isCompiled)
                .flatMap { it.getDeclaredProperties() }
                .partition { Modifier.PRIVATE in it.modifiers || Modifier.INTERNAL in it.modifiers }
        // A library can override its internal setting with a public one.
        val visibleNames = visible.map { it.simpleName.asString() }.toSet()
        hidden
            .filter { it.simpleName.asString() !in visibleNames && AnnotationValues.of(it, Setting::class) != null }
            .forEach { property -> problem(property)?.let { report(it, property, behavior) } }
    }

    /** Where to report a problem with [property]: compiled code has no source to point to. */
    private fun at(
        property: KSPropertyDeclaration,
        behavior: KSClassDeclaration,
    ): KSNode = if (SettingOverrides.isCompiled(property)) behavior else property

    private fun type(property: KSPropertyDeclaration): SettingType? = TYPES[ClassRules.nameOf(property.type.resolve())]

    /** Why generated code cannot use [property], or null. */
    private fun problem(property: KSPropertyDeclaration): String? {
        val name = property.simpleName.asString()
        val visibilities = setOf(SettingOverrides.visibility(property), SettingOverrides.setterVisibility(property))
        return when {
            type(property) == null -> "Setting '$name' must be a Float, Boolean or String"
            property.setter == null -> "Setting '$name' must be a var"
            Modifier.LATEINIT in property.modifiers -> "Setting '$name' needs an initial value, which is its default"
            property.extensionReceiver != null -> "Setting '$name' must not be an extension"
            SettingOverrides.isCompiled(property) && visibilities.any { it != Modifier.PUBLIC } ->
                "Setting '$name' and its setter must be public, because '${property.parentDeclaration?.simpleName?.asString()}' is in another module"
            !REACHABLE.containsAll(visibilities) -> "Setting '$name' and its setter must be public or internal"
            else -> null
        }
    }

    private fun report(
        problem: String,
        property: KSPropertyDeclaration,
        at: KSNode,
    ) {
        if (reported.add(property)) logger.error(problem, at)
    }

    private companion object {
        val TYPES = mapOf("kotlin.Float" to SettingType.NUMBER, "kotlin.Boolean" to SettingType.BOOLEAN, "kotlin.String" to SettingType.TEXT)
        val REACHABLE = setOf(Modifier.PUBLIC, Modifier.INTERNAL)
    }
}
