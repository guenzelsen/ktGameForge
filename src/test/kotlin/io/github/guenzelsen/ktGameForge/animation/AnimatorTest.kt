package io.github.guenzelsen.ktGameForge.animation

import io.github.guenzelsen.ktGameForge.scene.AnimationEvent
import io.github.guenzelsen.ktGameForge.scene.Animator
import io.github.guenzelsen.ktGameForge.scene.BodyTypes
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.ComponentTypes
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.Scene
import io.github.guenzelsen.ktGameForge.testing.update
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AnimatorTest {
    private companion object {
        val RENDER_RATES = listOf(30, 60, 144)
        const val STEP = 1f / 60f
    }

    private val slide =
        AnimationClip(
            "slide",
            2f,
            listOf(Track(position = listOf(Keyframe(0f, listOf(0f, 0f, 0f)), Keyframe(2f, listOf(4f, 0f, 0f))))),
            listOf(ClipEvent(1f, "halfway")),
        )

    private fun animated(
        mode: LoopMode = LoopMode.ONCE,
        speed: Float = 1f,
        autoPlay: Boolean = true,
    ): Pair<Scene, GameObject> {
        val scene = Scene()
        val obj = GameObject(null)
        obj.setComponents(
            listOf(
                ComponentFile(
                    type = ComponentTypes.ANIMATOR,
                    clips = listOf(slide),
                    clip = "slide",
                    loopMode = mode,
                    speed = speed,
                    autoPlay = autoPlay,
                ),
            ),
        )
        scene.add(obj)
        return scene to obj
    }

    private fun run(
        scene: Scene,
        seconds: Float,
    ) = repeat(Math.round(seconds / STEP)) { scene.update(STEP) }

    @Test fun `autoplay animator moves its owner and stops at the end of a once clip`() {
        val (scene, obj) = animated()
        run(scene, 1f)
        assertEquals(2f, obj.transform.position.x, 0.1f)
        run(scene, 3f)
        assertEquals(4f, obj.transform.position.x, 1e-4f)
        assertEquals(false, obj.component<Animator>()!!.playing)
    }

    @Test fun `speed scales playback`() {
        val (scene, obj) = animated(speed = 2f)
        run(scene, 1f)
        assertEquals(4f, obj.transform.position.x, 1e-4f)
    }

    @Test fun `events fire once when playback passes their time`() {
        val (scene, _) = animated(mode = LoopMode.LOOP)
        val seen = mutableListOf<String>()
        scene.events.subscribe<AnimationEvent> { seen += it.name }
        run(scene, 1.5f)
        assertEquals(listOf("halfway"), seen)
        run(scene, 1.6f)
        assertEquals(listOf("halfway", "halfway"), seen)
    }

    @Test fun `idle animator without autoplay leaves the transform alone`() {
        val (scene, obj) = animated(autoPlay = false)
        obj.transform.position.set(7f, 0f, 0f)
        run(scene, 0.5f)
        assertEquals(7f, obj.transform.position.x)
    }

    @Test fun `tracks resolve child objects by name path`() {
        val scene = Scene()
        val root = GameObject(null, name = "root")
        val child = GameObject(null, name = "leaf")
        root.addChild(child)
        val clip = AnimationClip("c", 1f, listOf(Track("leaf", position = listOf(Keyframe(0f, listOf(0f, 3f, 0f))))))
        root.setComponents(listOf(ComponentFile(type = ComponentTypes.ANIMATOR, clips = listOf(clip))))
        scene.add(root)
        run(scene, 0.1f)
        assertEquals(3f, child.transform.position.y)
    }

    @Test fun `animated platform carries a crate without lag at all frame rates`() {
        for (hz in RENDER_RATES) {
            val scene = Scene()

            fun box(
                body: String,
                y: Float,
                w: Float,
                h: Float,
                gravity: Boolean = true,
            ) = GameObject(null).also {
                it.transform.position.set(0f, y, 0f)
                it.setComponents(
                    listOf(
                        ComponentFile(type = ComponentTypes.COLLIDER, halfExtents = listOf(w / 2, h / 2, w / 2)),
                        ComponentFile(type = ComponentTypes.RIGID_BODY, body = body, gravity = gravity),
                    ),
                )
            }
            val floor = box(BodyTypes.STATIC, -0.5f, 40f, 1f)
            val platform = box(BodyTypes.KINEMATIC, 1f, 3f, 0.4f, gravity = false)
            val ride =
                AnimationClip(
                    "move",
                    2f,
                    listOf(Track(position = listOf(Keyframe(0f, listOf(0f, 1f, 0f)), Keyframe(2f, listOf(4f, 1f, 0f))))),
                )
            val animator = ComponentFile(type = ComponentTypes.ANIMATOR, clips = listOf(ride), loopMode = LoopMode.ONCE, autoPlay = false)
            platform.setComponents(platform.components.map { it.config } + animator)
            val crate = box(BodyTypes.DYNAMIC, 1.7f, 1f, 1f)
            listOf(floor, platform, crate).forEach(scene::add)
            repeat(hz * 2) { scene.update(1f / hz) }
            val startX = crate.transform.position.x
            platform.component<Animator>()!!.play("move")
            repeat(hz * 2 + 2) { scene.update(1f / hz) }
            assertEquals(4f, platform.transform.position.x, 0.01f)
            assertEquals(4f, crate.transform.position.x - startX, 0.05f, "crate not carried at $hz Hz")
            assertTrue(crate.transform.position.y > 1.5f, "crate fell off at $hz Hz")
        }
    }

    @Test fun `play stop and restart rebuild the animator and restore authored transforms`() {
        io.github.guenzelsen.ktGameForge.assets.AssetManager(io.github.guenzelsen.ktGameForge.testing.UnusedGraphicsResources).use { assets ->
            val (scene, obj) = animated(mode = LoopMode.LOOP)
            val authored =
                io.github.guenzelsen.ktGameForge.persistence.ScenePersistence
                    .capture(scene)
            run(scene, 1f)
            assertTrue(obj.transform.position.x > 1f)
            val saved =
                io.github.guenzelsen.ktGameForge.persistence.ScenePersistence
                    .capture(scene)
            assertEquals(authored.objects.single().components, saved.objects.single().components) // runtime state is not serialized
            io.github.guenzelsen.ktGameForge.persistence.ScenePersistence
                .apply(scene, authored, assets)
            val fresh = scene.gameObjects.single()
            assertNotNull(fresh.component<Animator>())
            assertEquals(0f, fresh.component<Animator>()!!.time)
            assertEquals(0f, fresh.transform.position.x)
            run(scene, 0.5f)
            assertEquals(1f, fresh.transform.position.x, 0.1f)
        }
    }
}
