package com.kotlin.game.engine.testing

import com.kotlin.game.engine.graphics.resource.GraphicsResourceFactory
import com.kotlin.game.engine.graphics.resource.MeshData
import com.kotlin.game.engine.graphics.resource.MeshResource
import com.kotlin.game.engine.graphics.resource.SkyboxResource
import com.kotlin.game.engine.graphics.resource.TextureResource
import org.joml.Vector3f

/** Uploads nothing: meshes are unit cubes, textures are empty handles, and a skybox is an error. Lets tests load real projects. */
object StubGraphicsResources : GraphicsResourceFactory {
    private const val HALF = 0.5f

    override fun createMesh(data: MeshData): MeshResource =
        object : MeshResource {
            override val min = Vector3f(-HALF)
            override val max = Vector3f(HALF)
            override val color = data.color
            override val importedTexture = data.importedTexture

            override fun close() {}
        }

    override fun createTexture(filePath: String): TextureResource =
        object : TextureResource {
            override fun close() {}
        }

    override fun createSkybox(filePaths: List<String>): SkyboxResource = error("The stub has no skybox")
}
