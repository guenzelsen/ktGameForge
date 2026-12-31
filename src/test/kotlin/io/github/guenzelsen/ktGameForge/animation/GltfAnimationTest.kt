package io.github.guenzelsen.ktGameForge.animation

import io.github.guenzelsen.ktGameForge.io.ModelLoader
import io.github.guenzelsen.ktGameForge.scene.GltfFixtures
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class GltfAnimationTest {
    @TempDir lateinit var directory: Path

    private fun check(file: Path) {
        val scene = ModelLoader.loadScene(file.toString())
        val clip = scene.clips.single()
        assertEquals("Lift", clip.name)
        assertEquals(2f, clip.duration, 1e-3f)
        val lift = assertNotNull(clip.tracks.firstOrNull { it.target == "Floor" })
        assertEquals(3f, ClipSampler.sample(lift, 2f).position!!.y, 1e-4f)
        assertEquals(1.5f, ClipSampler.sample(lift, 1f).position!!.y, 1e-3f)
        val turn = assertNotNull(clip.tracks.firstOrNull { it.target == "Wall" })
        assertEquals(Interpolation.STEP, turn.rotation.first().interpolation)
        assertEquals(0f, ClipSampler.sample(turn, 1.9f).rotation!!.y, 1e-3f)
        assertEquals(90f, ClipSampler.sample(turn, 2f).rotation!!.y, 1e-2f)
    }

    @Test fun `gltf node animations import with relative targets and interpolation`() = check(GltfFixtures.writeExternal(directory, animated = true))

    @Test fun `glb with embedded data imports the same clip`() = check(GltfFixtures.writeBinary(directory, animated = true))

    @Test fun `models without animations have no clips`() {
        assertEquals(emptyList(), ModelLoader.loadScene(GltfFixtures.writeExternal(directory).toString()).clips)
    }
}
