package io.github.guenzelsen.ktGameForge.kernel

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

class ServiceRegistryTest {
    private interface Greeter

    private class Impl : Greeter

    @Test
    fun `services are found through their interface and replaced on re-registration`() {
        val registry = ServiceRegistry()
        assertNull(registry.find<Greeter>())
        val first = Impl()
        registry.register<Greeter>(first)
        assertSame(first, registry.require<Greeter>())
        val second = Impl()
        registry.register<Greeter>(second)
        assertSame(second, registry.require<Greeter>())
    }

    @Test
    fun `requiring a missing service names it`() {
        val error = assertFailsWith<IllegalStateException> { ServiceRegistry().require<Greeter>() }
        kotlin.test.assertTrue(error.message!!.contains("Greeter"))
    }
}
