package io.github.guenzelsen.ktGameForge.diagnostics

import io.github.guenzelsen.ktGameForge.gui.EditorSession
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.Scene

/** Measures snapshot edit cost and retained history on a deterministic large hierarchy. */
object EditorBenchmark {
    private const val ROOMS = 20
    private const val PROPS_PER_ROOM = 25
    private const val WARMUP_EDITS = 10
    private const val MEASURED_EDITS = 50
    private const val NANOSECONDS_PER_MILLISECOND = 1_000_000.0

    /** Runs the headless large-scene history measurement. */
    fun run() {
        val scene = Scene()
        repeat(ROOMS) { roomIndex ->
            val room = GameObject(null, name = "Room $roomIndex")
            repeat(PROPS_PER_ROOM) { propIndex ->
                room.addChild(
                    GameObject(null, name = "Prop $propIndex").also {
                        it.transform.position.set(propIndex.toFloat(), 0f, roomIndex.toFloat())
                    },
                )
            }
            scene.add(room)
        }
        val session = EditorSession(scene) { error("Benchmark does not invoke restore") }
        val prop =
            scene.gameObjects
                .first()
                .children
                .first()
        repeat(WARMUP_EDITS) {
            prop.transform.position.x += 1f
            session.commit()
        }
        val start = System.nanoTime()
        repeat(MEASURED_EDITS) {
            prop.transform.position.x += 1f
            session.commit()
        }
        val elapsed = (System.nanoTime() - start) / NANOSECONDS_PER_MILLISECOND / MEASURED_EDITS
        println("Editor benchmark: ${scene.objects().size} objects, $WARMUP_EDITS warmups, $MEASURED_EDITS committed property edits")
        println("Commit mean: %.3f ms; retained undo/redo snapshots: %.2f MiB".format(elapsed, session.historyBytes / 1048576.0))
        println(
            "Machine: ${System.getProperty(
                "os.name",
            )} ${System.getProperty(
                "os.arch",
            )}, Java ${System.getProperty("java.version")}, CPUs ${Runtime.getRuntime().availableProcessors()}",
        )
    }
}
