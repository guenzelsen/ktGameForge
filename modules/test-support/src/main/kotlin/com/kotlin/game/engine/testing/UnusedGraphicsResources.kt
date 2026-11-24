package com.kotlin.game.engine.testing

import com.kotlin.game.engine.graphics.resource.GraphicsResourceFactory
import com.kotlin.game.engine.graphics.resource.MeshData
import com.kotlin.game.engine.graphics.resource.MeshResource
import com.kotlin.game.engine.graphics.resource.SkyboxResource
import com.kotlin.game.engine.graphics.resource.TextureResource

/** Supplies tests that never upload graphics resources. */
object UnusedGraphicsResources : GraphicsResourceFactory {
    override fun createMesh(data: MeshData): MeshResource = error("Unexpected mesh upload")

    override fun createTexture(filePath: String): TextureResource = error("Unexpected texture upload")

    override fun createSkybox(filePaths: List<String>): SkyboxResource = error("Unexpected skybox upload")
}
