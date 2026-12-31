package io.github.guenzelsen.ktGameForge.scene

import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.assets.ProjectFiles
import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.graphics.resource.GraphicsResourceFactory
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshData
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshResource
import io.github.guenzelsen.ktGameForge.graphics.resource.SkyboxResource
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureResource
import io.github.guenzelsen.ktGameForge.persistence.ScenePersistence
import io.github.guenzelsen.ktGameForge.testing.player
import io.github.guenzelsen.ktGameForge.testing.update
import org.joml.Vector3f
import org.junit.jupiter.api.Test
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Walks the movement course at the back of the linked-rooms sample, using the sample's own collider shapes. */
class LinkedRoomsCourseTest {
    private companion object {
        const val STEP_SECONDS = 1f / 60f
        const val EYE_HEIGHT = 1.6f
        const val WALK_SPEED = 2f
        const val RAMP_TOP = 1f
        const val STAIR_TOP = 0.9f
        const val HEIGHT_TOLERANCE = 0.05f
        const val PLATFORM_TOLERANCE = 0.1f
        const val PLATFORM_SECONDS = 2f
        const val MINIMUM_PLATFORM_TRAVEL = 1f
    }

    private fun withSample(block: (Scene) -> Unit) {
        AssetManager(
            object : GraphicsResourceFactory {
                override fun createMesh(data: MeshData): MeshResource =
                    object : MeshResource {
                        override val min = Vector3f(-0.5f)
                        override val max = Vector3f(0.5f)
                        override val color = data.color
                        override val importedTexture = data.importedTexture

                        override fun close() {}
                    }

                override fun createTexture(filePath: String): TextureResource =
                    object : TextureResource {
                        override fun close() {}
                    }

                override fun createSkybox(filePaths: List<String>): SkyboxResource = error("No skybox in the sample")
            },
        ).use { assets ->
            assets.project = ProjectFiles.open(Path.of("samples/linked-rooms"))
            val file = SceneFiles.read(assets.project!!.startupScene)
            val scene = Scene()
            ScenePersistence.apply(scene, file, assets, refreshPrefabs = true)
            block(scene)
            scene.cleanup()
        }
    }

    private fun feet(scene: Scene) = scene.player.position.y - EYE_HEIGHT

    private fun stepFor(
        scene: Scene,
        seconds: Float,
        onStep: () -> Unit = {},
    ) {
        repeat((seconds / STEP_SECONDS).toInt()) {
            scene.update(STEP_SECONDS)
            onStep()
        }
    }

    @Test fun `course ramp and stairs are walkable from the first room`() =
        withSample { scene ->
            scene.player.teleport(Vector3f(0f, EYE_HEIGHT, 6f))
            scene.player.intent.walk
                .set(0f, 0f, WALK_SPEED)
            var highestOnRamp = 0f
            var highestOnStairs = 0f
            stepFor(scene, 10f) {
                val z = scene.player.position.z
                if (z in 13f..16f) highestOnRamp = maxOf(highestOnRamp, feet(scene))
                if (z in 18f..24f) highestOnStairs = maxOf(highestOnStairs, feet(scene))
            }
            assertTrue(highestOnRamp >= RAMP_TOP - HEIGHT_TOLERANCE, "ramp top not reached, highest $highestOnRamp")
            assertTrue(highestOnStairs >= STAIR_TOP - HEIGHT_TOLERANCE, "stairs top not reached, highest $highestOnStairs")
        }

    @Test fun `course platform carries the player across`() =
        withSample { scene ->
            val platform = scene.objects().first { it.name == "Course moving platform" }
            val startX = platform.transform.position.x
            scene.player.teleport(Vector3f(startX, STAIR_TOP + EYE_HEIGHT, platform.transform.position.z))
            stepFor(scene, PLATFORM_SECONDS)
            // The player starts at the platform's centre and must stay there while the platform slides along x.
            assertTrue(platform.transform.position.x - startX > MINIMUM_PLATFORM_TRAVEL, "platform did not move")
            assertEquals(platform.transform.position.x, scene.player.position.x, PLATFORM_TOLERANCE, "player not carried")
            assertEquals(STAIR_TOP, feet(scene), HEIGHT_TOLERANCE, "player left the platform")
        }
}
