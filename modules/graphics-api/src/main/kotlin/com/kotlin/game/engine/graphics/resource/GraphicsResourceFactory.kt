package com.kotlin.game.engine.graphics.resource

/** Creates backend resources after its graphics context is ready. */
interface GraphicsResourceFactory {
    fun createMesh(data: MeshData): MeshResource

    fun createTexture(filePath: String): TextureResource

    /**
     * Creates a tangent-space normal map. The pixel bytes must reach the shader unconverted, so backends that
     * decode colour textures from sRGB override this; the default suits backends that sample raw bytes.
     */
    fun createNormalMap(filePath: String): TextureResource = createTexture(filePath)

    fun createSkybox(filePaths: List<String>): SkyboxResource
}
