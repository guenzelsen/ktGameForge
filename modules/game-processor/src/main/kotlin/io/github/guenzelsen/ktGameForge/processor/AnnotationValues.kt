package io.github.guenzelsen.ktGameForge.processor

import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSAnnotation
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSDeclaration
import com.google.devtools.ksp.symbol.KSType
import kotlin.reflect.KClass

/**
 * The arguments of one [annotation]. In code that does not compile they can be missing or of a wrong type, so read them
 * only when [areValid].
 */
internal class AnnotationValues private constructor(
    private val annotation: KSAnnotation,
) {
    /** Whether every argument has a value of its parameter's type. */
    fun areValid(): Boolean {
        val type = ClassRules.declarationOf(annotation.annotationType.resolve()) as? KSClassDeclaration
        return type
            ?.primaryConstructor
            ?.parameters
            .orEmpty()
            .all { parameter ->
                val value = value(checkNotNull(parameter.name).asString())
                when (val expected = ClassRules.nameOf(parameter.type.resolve())) {
                    String::class.qualifiedName -> value is String
                    Array::class.qualifiedName -> value is List<*> && value.all { it is KSType && !it.isError }
                    else -> entry(value)?.parentDeclaration?.qualifiedName?.asString() == expected
                }
            }
    }

    fun text(name: String): String = value(name) as String

    /** The qualified names of the classes that the argument [name] lists. */
    fun classNames(name: String): List<String> = (value(name) as List<*>).mapNotNull { ClassRules.nameOf(it as KSType) }

    /** The entry of the enum [E] that the argument [name] refers to. */
    inline fun <reified E : Enum<E>> entry(name: String): E = enumValueOf(checkNotNull(entryName(name)))

    fun entryName(name: String): String? = entry(value(name))?.simpleName?.asString()

    private fun value(name: String): Any? = annotation.arguments.firstOrNull { it.name?.asString() == name }?.value

    private fun entry(value: Any?): KSDeclaration? = value as? KSClassDeclaration ?: (value as? KSType)?.declaration

    companion object {
        /** The arguments of the [annotation] on [symbol], also when it is used under an alias, or null without one. */
        fun of(
            symbol: KSAnnotated,
            annotation: KClass<out Annotation>,
        ): AnnotationValues? =
            symbol.annotations
                .firstOrNull { ClassRules.nameOf(it.annotationType.resolve()) == annotation.java.name }
                ?.let(::AnnotationValues)
    }
}
