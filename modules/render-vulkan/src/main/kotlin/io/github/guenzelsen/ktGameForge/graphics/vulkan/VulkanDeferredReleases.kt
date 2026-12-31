package io.github.guenzelsen.ktGameForge.graphics.vulkan

/**
 * Delays destruction of GPU objects until every frame that may reference them has completed.
 *
 * Releases are keyed by frame serial: a release queued for serial `n` runs once [collect] reports
 * that frame `n` and every earlier frame have finished on the GPU.
 */
internal class VulkanDeferredReleases : AutoCloseable {
    private val pending = ArrayDeque<Pair<Long, () -> Unit>>()

    /** Number of releases still waiting for their frame to complete. */
    val size: Int get() = pending.size

    /** Queues [release] to run after frame [lastUsedSerial] completes. */
    fun retire(
        lastUsedSerial: Long,
        release: () -> Unit,
    ) {
        val index = pending.indexOfFirst { it.first > lastUsedSerial }
        if (index < 0) pending.addLast(lastUsedSerial to release) else pending.add(index, lastUsedSerial to release)
    }

    /** Runs every release whose frame serial is at most [completedSerial]. */
    fun collect(completedSerial: Long) {
        while (pending.isNotEmpty() && pending.first().first <= completedSerial) pending.removeFirst().second()
    }

    /** Runs all pending releases; the caller must have waited for the device to become idle. */
    fun flush() = collect(Long.MAX_VALUE)

    override fun close() = flush()
}
