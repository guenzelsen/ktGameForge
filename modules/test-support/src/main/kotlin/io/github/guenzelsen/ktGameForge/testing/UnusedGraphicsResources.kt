package io.github.guenzelsen.ktGameForge.testing

import io.github.guenzelsen.ktGameForge.graphics.resource.GraphicsResourceFactory
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshData
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshResource
import io.github.guenzelsen.ktGameForge.graphics.resource.SkyboxResource
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureResource

/** Supplies tests that never upload graphics resources. */
object UnusedGraphicsResources : GraphicsResourceFactory {
    override fun createMesh(data: MeshData): MeshResource = error("Unexpected mesh upload")

    override fun createTexture(filePath: String): TextureResource = error("Unexpected texture upload")

    override fun createSkybox(filePaths: List<String>): SkyboxResource = error("Unexpected skybox upload")
}
