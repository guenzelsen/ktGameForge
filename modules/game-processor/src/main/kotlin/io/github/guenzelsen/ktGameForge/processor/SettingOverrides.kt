package io.github.guenzelsen.ktGameForge.processor

import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSDeclaration
import com.google.devtools.ksp.symbol.KSPropertyDeclaration
import com.google.devtools.ksp.symbol.Modifier
import io.github.guenzelsen.ktGameForge.scene.Setting

/**
 * What an overriding property takes over from those it overrides. A class can override a property of several supertypes
 * at once, of which KSP's `findOverridee` returns only one, so they are found by name. Kotlin allows equal names in a
 * hierarchy only for overrides, extensions, and properties that the subclass cannot see.
 */
internal object SettingOverrides {
    /** Visibility modifiers from the narrowest to the widest. */
    private val VISIBILITIES = listOf(Modifier.PRIVATE, Modifier.PROTECTED, Modifier.INTERNAL, Modifier.PUBLIC)

    /** The annotation that makes [property], as seen in [type], a setting: its own, or one on a property it overrides. */
    fun annotation(
        property: KSPropertyDeclaration,
        type: KSClassDeclaration,
    ): AnnotationValues? =
        AnnotationValues.of(property, Setting::class)
            ?: overridden(property, type).firstNotNullOfOrNull { (inherited, supertype) -> annotation(inherited, supertype) }

    /** The visibility modifier that applies to [property], written or not. */
    fun visibility(property: KSPropertyDeclaration): Modifier = written(property.modifiers) ?: inherited(property, ::visibility)

    /** The visibility modifier that applies to the setter of [property], written or not. */
    fun setterVisibility(property: KSPropertyDeclaration): Modifier =
        written(property.setter?.modifiers.orEmpty())
            ?: written(property.modifiers)
            ?: inherited(property, ::setterVisibility)

    private fun written(modifiers: Set<Modifier>): Modifier? = VISIBILITIES.firstOrNull { it in modifiers }

    /** The widest [visibility] among the properties that [property] overrides, as in Kotlin. */
    private fun inherited(
        property: KSPropertyDeclaration,
        visibility: (KSPropertyDeclaration) -> Modifier,
    ): Modifier =
        (property.parentDeclaration as? KSClassDeclaration)
            ?.let { overridden(property, it) }
            .orEmpty()
            .map { (inherited) -> visibility(inherited) }
            .maxByOrNull(VISIBILITIES::indexOf) ?: Modifier.PUBLIC

    /** What [property] overrides in each direct supertype of [type], with that supertype. */
    private fun overridden(
        property: KSPropertyDeclaration,
        type: KSClassDeclaration,
    ): Sequence<Pair<KSPropertyDeclaration, KSClassDeclaration>> =
        type.superTypes
            .mapNotNull { ClassRules.declarationOf(it.resolve()) as? KSClassDeclaration }
            .mapNotNull { supertype -> supertype.getAllProperties().firstOrNull { overrides(property, it) }?.let { it to supertype } }

    private fun overrides(
        property: KSPropertyDeclaration,
        inherited: KSPropertyDeclaration,
    ): Boolean {
        val isHidden = Modifier.PRIVATE in inherited.modifiers || Modifier.INTERNAL in inherited.modifiers && isCompiled(inherited) && !isCompiled(property)
        return !isHidden &&
            inherited.simpleName.asString() == property.simpleName.asString() &&
            inherited.extensionReceiver == null &&
            property.extensionReceiver == null
    }

    /** Whether [declaration] comes from another module, whose internals the game cannot use. */
    fun isCompiled(declaration: KSDeclaration): Boolean = declaration.containingFile == null
}
