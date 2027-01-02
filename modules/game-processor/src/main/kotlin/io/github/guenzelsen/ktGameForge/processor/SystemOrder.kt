package io.github.guenzelsen.ktGameForge.processor

/** Sorts systems by which of them must run first. */
internal class SystemOrder(
    /** For every system, by class name, the systems that run before it. */
    private val predecessors: Map<String, Set<String>>,
) {
    /** All systems in the order they run, by name where no rule decides. Empty when there is a [circle]. */
    val sorted: List<String>

    /** Systems that each run after the next one, with the first repeated at the end, or empty when all can be sorted. */
    val circle: List<String>

    init {
        val placed = LinkedHashSet<String>()
        val waiting = predecessors.keys.toSortedSet()
        while (true) {
            val next = waiting.firstOrNull { placed.containsAll(predecessors.getValue(it)) } ?: break
            waiting.remove(next)
            placed.add(next)
        }
        circle = if (waiting.isEmpty()) emptyList() else circleIn(waiting)
        sorted = if (waiting.isEmpty()) placed.toList() else emptyList()
    }

    /** Every system in [waiting] runs after another one in it, so following those must come back to a visited one. */
    private fun circleIn(waiting: Set<String>): List<String> {
        val path = mutableListOf(waiting.first())
        while (true) {
            val next = predecessors.getValue(path.last()).filter(waiting::contains).min()
            val start = path.indexOf(next)
            path.add(next)
            if (start >= 0) return path.drop(start)
        }
    }
}
