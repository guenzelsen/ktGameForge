package io.github.guenzelsen.ktGameForge.gui

import java.nio.file.Path

/**
 * Autosaved work that the user has not decided about yet: that of the open scene, and that of an untitled scene, which
 * belongs to no project and is therefore offered whatever is open.
 *
 * @param untitled where edits of an untitled scene are kept, or null if they are not.
 */
class RecoveryOffers(
    private val untitled: Path?,
    initialScene: Path?,
) {
    private var open = available(listOfNotNull(initialScene, untitled))

    /** The scene to ask about next, or null. */
    val current: Path? get() = open.firstOrNull()

    /** Whether [scene] stands for the untitled scene, which has no file of its own. */
    fun isUntitled(scene: Path) = scene == untitled

    /** Ends the question about [scene] without touching the autosaved work. */
    fun close(scene: Path) {
        // Not minus: a Path is also a collection of its segments, which that would remove instead.
        open = open.filter { it != scene }
    }

    /** Offers the work on a newly opened [scene], or nothing new for an untitled one. */
    fun sceneOpened(scene: Path?) {
        open = available(listOfNotNull(scene, untitled?.takeIf { it in open }))
    }

    /**
     * Where the edits of the open [scene] are autosaved. Null while an untitled scene would overwrite or delete older
     * untitled work that is still being offered.
     */
    fun autosavePath(scene: Path?): Path? = scene ?: untitled?.takeUnless { it in open }

    private fun available(scenes: List<Path>) = scenes.filter(SceneRecovery::available)
}
