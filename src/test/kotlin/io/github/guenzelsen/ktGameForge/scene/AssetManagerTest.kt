package io.github.guenzelsen.ktGameForge.scene

import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.graphics.resource.GraphicsResourceFactory
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshData
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshResource
import io.github.guenzelsen.ktGameForge.graphics.resource.SkyboxResource
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureResource
import org.joml.Vector3f
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class AssetManagerTest {
    @Test
    fun `caches backend resources and closes each owned mesh once`() {
        val created = mutableListOf<FakeMesh>()
        val factory =
            object : GraphicsResourceFactory {
                override fun createMesh(data: MeshData): MeshResource = FakeMesh(data).also(created::add)

                override fun createTexture(filePath: String): TextureResource = error("Unexpected texture")

                override fun createSkybox(filePaths: List<String>): SkyboxResource = error("Unexpected skybox")
            }
        AssetManager(factory).use { assets ->
            assertSame(assets.cube(), assets.cube())
            assertSame(assets.floor(5f), assets.floor(5f))
            assertEquals(2, created.size)
            assertEquals(listOf(0, 0), created.map(FakeMesh::closeCount))
        }
        assertEquals(listOf(1, 1), created.map(FakeMesh::closeCount))
    }

    private class FakeMesh(
        data: MeshData,
    ) : MeshResource {
        override val min = Vector3f()
        override val max = Vector3f()
        override val color: Vector3f = data.color
        override val importedTexture: String? = data.importedTexture
        var closeCount = 0

        override fun close() {
            closeCount++
        }
    }
}
