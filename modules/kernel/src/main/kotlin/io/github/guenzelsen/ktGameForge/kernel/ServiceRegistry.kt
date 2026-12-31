package io.github.guenzelsen.ktGameForge.kernel

import kotlin.reflect.KClass

/** Lets systems find each other through an interface type instead of a concrete class. */
class ServiceRegistry {
    private val services = HashMap<KClass<*>, Any>()

    /** Registers [service] under [type], replacing an earlier registration. */
    fun <T : Any> register(
        type: KClass<T>,
        service: T,
    ) {
        services[type] = service
    }

    /** Registers [service] under its interface type [T]. */
    inline fun <reified T : Any> register(service: T) = register(T::class, service)

    /** Returns the service registered as [type], or null. */
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> find(type: KClass<T>): T? = services[type] as T?

    /** Returns the service registered as [T], or null. */
    inline fun <reified T : Any> find(): T? = find(T::class)

    /** Returns the service registered as [T], failing with a clear message when no system provides it. */
    inline fun <reified T : Any> require(): T = checkNotNull(find(T::class)) { "No ${T::class.simpleName} registered" }
}
