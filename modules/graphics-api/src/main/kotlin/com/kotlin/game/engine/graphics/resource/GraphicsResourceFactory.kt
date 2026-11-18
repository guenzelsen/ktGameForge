package com.kotlin.game.engine.graphics.resource

/** Creates backend resources after its graphics context is ready. */
interface GraphicsResourceFactory {
    fun createMesh(data: MeshData): MeshResource
    fun createTexture(filePath: String): TextureResource
    fun createSkybox(filePaths: List<String>): SkyboxResource
}
