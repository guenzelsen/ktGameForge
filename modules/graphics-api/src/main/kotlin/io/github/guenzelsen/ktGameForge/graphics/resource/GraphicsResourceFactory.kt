package io.github.guenzelsen.ktGameForge.graphics.resource

/** Creates backend resources after its graphics context is ready. */
interface GraphicsResourceFactory {
    fun createMesh(data: MeshData): MeshResource

    fun createTexture(filePath: String): TextureResource

    /**
     * Creates a tangent-space normal map. The pixel bytes must reach the shader unconverted, so backends that
     * decode colour textures from sRGB override this; the default suits backends that sample raw bytes.
     */
    fun createNormalMap(filePath: String): TextureResource = createTexture(filePath)

    /**
     * [createTexture] with a magnification filter; backends that sample textures override it. [usesAlpha] says whether
     * materials read the texture's alpha: if not, texels count for their colour whatever their alpha is.
     */
    fun createTexture(
        filePath: String,
        filter: TextureFilter,
        usesAlpha: Boolean,
    ): TextureResource = createTexture(filePath)

    /** [createNormalMap] with a magnification filter; backends that sample textures override it. */
    fun createNormalMap(
        filePath: String,
        filter: TextureFilter,
    ): TextureResource = createNormalMap(filePath)

    fun createSkybox(filePaths: List<String>): SkyboxResource
}
