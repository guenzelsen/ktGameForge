package com.kotlin.game.engine.scene

import com.kotlin.game.engine.assets.AssetManager
import com.kotlin.game.engine.graphics.resource.GraphicsResourceFactory
import com.kotlin.game.engine.graphics.resource.MeshData
import com.kotlin.game.engine.graphics.resource.MeshResource
import com.kotlin.game.engine.graphics.resource.SkyboxResource
import com.kotlin.game.engine.graphics.resource.TextureResource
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
