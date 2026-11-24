package com.kotlin.game.engine.diagnostics

import com.kotlin.game.engine.assets.AssetManager
import com.kotlin.game.engine.controls.ObjectInteraction
import com.kotlin.game.engine.core.Simulation
import com.kotlin.game.engine.graphics.port.GraphicsPort
import com.kotlin.game.engine.gui.EditorSession
import com.kotlin.game.engine.math.Camera
import com.kotlin.game.engine.math.Ray
import com.kotlin.game.engine.persistence.Prefabs
import com.kotlin.game.engine.persistence.ScenePersistence
import com.kotlin.game.engine.physics.api.PlayerBody
import com.kotlin.game.engine.scene.MeshRenderer
import com.kotlin.game.engine.scene.SceneFile
import com.kotlin.game.engine.scene.SceneRenderView
import org.joml.Vector3f

/** Runs the bundled puzzle through the same interaction and fixed-step APIs as the player. */
object GameplaySmokeTest {
    /** Runs the built-in diagnostic. */
    fun run(
        editor: EditorSession,
        assets: AssetManager,
        renderer: GraphicsPort,
        simulation: Simulation,
    ) {
        editor.stop()
        val original = ScenePersistence.capture(editor.scene)
        val textured = assets.modelObject("models/textured-panel.obj")
        check(
            textured.children
                .single()
                .component<MeshRenderer>()!!
                .config.texture == "textures/texture.png",
        )
        val cloned =
            ScenePersistence.buildObject(
                Prefabs.instantiate(SceneFile(objects = listOf(ScenePersistence.captureObject(textured)))),
                assets,
            )
        check(cloned.children.single().texture != null)
        editor.play()
        val scene = editor.scene
        val crate = scene.objects().first { it.name == "Crate" }
        val plate = scene.objects().first { it.name == "Plate" }
        val door = scene.objects().first { it.name == "Door" }
        val initialDoorY = door.transform.position.y
        val interaction = ObjectInteraction(scene)
        val puzzle = simulation.puzzle
        val player = scene.services.require<PlayerBody>()
        check(!interaction.pickUp(Ray(Vector3f(-1f, 0.6f, 20f), Vector3f(0f, 0f, -1f))))
        check(interaction.pickUp(Ray(Vector3f(-1f, 0.6f, 5f), Vector3f(0f, 0f, -1f))))
        interaction.moveHeld(Vector3f(plate.transform.position).add(0f, 1f, 0f))
        simulation.step(1f / 60f)
        check(!puzzle.plateActive)
        interaction.release()
        repeat(180) { simulation.step(1f / 60f) }
        check(puzzle.plateActive && door.transform.position.y > initialDoorY + 3f)
        player.position.set(0f, 1.8f, -9f)
        simulation.step(1f / 60f)
        check(puzzle.completed)
        editor.stop()
        check(ScenePersistence.capture(scene) == original)
        check(!puzzle.completed)
        editor.play()
        check(
            scene
                .objects()
                .first { it.name == "Door" }
                .transform.position.y == initialDoorY,
        )
        val sources = renderer.sceneShaderSources
        check(!renderer.reloadShaderSources(Result.success(shaderSource(sources.vertex)), Result.success("invalid GLSL")))
        check(!renderer.shaderError.isNullOrBlank())
        renderer.render(SceneRenderView.of(scene, assets::skybox), Camera(1920, 1080)) // Last working program must still render.
        check(renderer.reloadShaderSources(Result.success(shaderSource(sources.vertex)), Result.success(shaderSource(sources.fragment))))
        println(
            "Gameplay smoke passed: imported texture, prefab, distance limit, pickup/drop, plate, door, exit, restart, shader failure/recovery",
        )
    }

    private fun shaderSource(name: String): String = checkNotNull(javaClass.getResource("/shaders/$name")) { "Missing smoke-test shader: $name" }.readText()
}
