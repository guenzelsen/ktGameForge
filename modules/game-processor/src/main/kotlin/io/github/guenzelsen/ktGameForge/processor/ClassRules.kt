package io.github.guenzelsen.ktGameForge.processor

import com.google.devtools.ksp.isInternal
import com.google.devtools.ksp.isPublic
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSDeclaration
import com.google.devtools.ksp.symbol.KSNode
import com.google.devtools.ksp.symbol.KSType
import com.google.devtools.ksp.symbol.KSTypeAlias
import com.google.devtools.ksp.symbol.Modifier

/** Checks shared by the annotated classes: whether generated code in another package can create them. */
internal class ClassRules(
    private val resolver: Resolver,
    private val logger: KSPLogger,
) {
    /** Whether generated code can create [type] as a [base] with one of [constructors], reporting the first problem. */
    fun canCreate(
        type: KSClassDeclaration,
        base: String,
        constructors: Set<List<String>>,
    ): Boolean {
        val constructor = type.primaryConstructor
        val parameters = constructor?.parameters.orEmpty().map { it.type.resolve() }
        val name = type.simpleName.asString()
        val problem =
            when {
                type.classKind != ClassKind.CLASS -> "'$name' must be a class"
                !isReachable(type) -> "'$name' must be public or internal, and not local"
                Modifier.ABSTRACT in type.modifiers || Modifier.SEALED in type.modifiers -> "'$name' must not be abstract"
                Modifier.INNER in type.modifiers -> "'$name' must not be an inner class"
                type.typeParameters.isNotEmpty() -> "'$name' must not have type parameters"
                !isA(type, base) -> "'$name' must extend ${base.substringAfterLast('.')}"
                constructor == null || !isVisible(constructor) || parameters.map(::nameOf) !in constructors ->
                    "'$name' needs a primary constructor with ${describe(constructors)}"
                else -> return true
            }
        return report(problem, type)
    }

    /** Whether generated code can name [declaration]. */
    fun isReachable(declaration: KSDeclaration): Boolean = declaration.qualifiedName != null && generateSequence(declaration) { it.parentDeclaration }.all(::isVisible)

    /** Logs [problem], which fails the build, and returns false. */
    fun report(
        problem: String,
        at: KSNode,
    ): Boolean {
        logger.error(problem, at)
        return false
    }

    private fun isVisible(declaration: KSDeclaration) = declaration.isPublic() || declaration.isInternal()

    private fun isA(
        type: KSClassDeclaration,
        base: String,
    ): Boolean {
        val expected = checkNotNull(resolver.getClassDeclarationByName(resolver.getKSNameFromString(base))) { "$base is not on the classpath" }
        return expected.asStarProjectedType().isAssignableFrom(type.asStarProjectedType())
    }

    private fun describe(constructors: Set<List<String>>) =
        constructors.joinToString(" or ") { parameters ->
            if (parameters.isEmpty()) "no parameters" else "only a ${parameters.joinToString { it.substringAfterLast('.') }}"
        }

    companion object {
        /** The qualified name of [type] behind any type alias, or null when it is nullable or has none. */
        fun nameOf(type: KSType): String? = declarationOf(type)?.qualifiedName?.asString()

        /** The declaration of [type] behind any type alias, or null when it is nullable. */
        fun declarationOf(type: KSType): KSDeclaration? {
            var current = type
            while (!current.isMarkedNullable) {
                val declaration = current.declaration
                if (declaration !is KSTypeAlias) return declaration
                current = declaration.type.resolve()
            }
            return null
        }
    }
}
