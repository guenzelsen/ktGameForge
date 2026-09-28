package com.kotlin.game.engine.graphics

import com.kotlin.game.engine.core.port.GraphicsResourceFactory
import com.kotlin.game.engine.core.port.MeshResource
import com.kotlin.game.engine.core.port.SkyboxResource
import com.kotlin.game.engine.core.port.TextureResource

/** Supplies tests that never upload graphics resources. */
object UnusedGraphicsResources : GraphicsResourceFactory {
    override fun createMesh(data: MeshData): MeshResource = error("Unexpected mesh upload")
    override fun createTexture(filePath: String): TextureResource = error("Unexpected texture upload")
    override fun createSkybox(filePaths: List<String>): SkyboxResource = error("Unexpected skybox upload")
}
