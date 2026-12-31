package io.github.guenzelsen.ktGameForge.kernel

import kotlin.reflect.KClass

/** Synchronous publish/subscribe channel that decouples systems. Handlers run in subscription order on the publisher's thread. */
class EventBus {
    private val handlers = HashMap<KClass<*>, MutableList<(Any) -> Unit>>()

    /** Calls [handler] for every published event of type [T]. */
    fun <T : Any> subscribe(
        type: KClass<T>,
        handler: (T) -> Unit,
    ) {
        @Suppress("UNCHECKED_CAST")
        handlers.getOrPut(type) { mutableListOf() }.add { handler(it as T) }
    }

    /** Calls [handler] for every published event of type [T]. */
    inline fun <reified T : Any> subscribe(noinline handler: (T) -> Unit) = subscribe(T::class, handler)

    /** Delivers [event] to the handlers subscribed to its exact type. */
    fun publish(event: Any) {
        handlers[event::class]?.toList()?.forEach { it(event) }
    }
}
