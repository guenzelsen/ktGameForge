package com.kotlin.game.engine.io

import com.kotlin.game.engine.graphics.Mesh
import org.joml.Vector3f
import org.lwjgl.assimp.AIColor4D
import org.lwjgl.assimp.AIMaterial
import org.lwjgl.assimp.AIString
import org.lwjgl.assimp.AIMesh
import org.lwjgl.assimp.Assimp
import java.io.File

/** Imports model meshes using Assimp. */
object ModelLoader {
    private const val DIFFUSE_TEXTURE_INDEX = 0
    private const val PRIMARY_UV_CHANNEL = 0
    private const val DEFAULT_COLOR_CHANNEL = 1f

    /** Imports all meshes from a model asset. */
    fun loadModel(filePath: String): List<Mesh> {
        val file = File(filePath)
        if (!file.exists()) {
            throw RuntimeException("Model file not found: $filePath")
        }

        val scene = Assimp.aiImportFile(
            filePath,
            Assimp.aiProcess_Triangulate or
                    Assimp.aiProcess_GenNormals or
                    Assimp.aiProcess_JoinIdenticalVertices
        )

        if (scene == null) {
            throw RuntimeException("Assimp Error: ${Assimp.aiGetErrorString()}")
        }
        try {
            if (scene.mRootNode() == null) {
                throw RuntimeException("Assimp scene has no root node: $filePath")
            }
            val materials = ArrayList<Vector3f>()
            val texturePaths = ArrayList<String?>()
            val materialCount = scene.mNumMaterials()

            for (i in 0 until materialCount) {
                val material = AIMaterial.create(scene.mMaterials()!!.get(i))

                val texturePath = AIString.create()
                val textureResult = Assimp.aiGetMaterialTexture(material, Assimp.aiTextureType_DIFFUSE, DIFFUSE_TEXTURE_INDEX, texturePath,
                    null as java.nio.IntBuffer?, null, null, null, null, null)
                texturePaths.add(if (textureResult == Assimp.aiReturn_SUCCESS) texturePath.dataString() else null)
                val colorWrapper = AIColor4D.create()

                val result = Assimp.aiGetMaterialColor(
                    material,
                    Assimp.AI_MATKEY_COLOR_DIFFUSE,
                    Assimp.aiTextureType_NONE,
                    DIFFUSE_TEXTURE_INDEX,
                    colorWrapper
                )

                if (result == Assimp.aiReturn_SUCCESS) {
                    materials.add(Vector3f(colorWrapper.r(), colorWrapper.g(), colorWrapper.b()))
                } else {
                    materials.add(Vector3f(DEFAULT_COLOR_CHANNEL))
                }
            }

            val meshList = ArrayList<Mesh>()
            val meshCount = scene.mMeshes()?.remaining() ?: 0

            try {
                for (i in 0 until meshCount) {
                    val aiMesh = AIMesh.create(scene.mMeshes()!!.get(i))
                    meshList.add(processMesh(aiMesh, materials).also { it.importedTexture = texturePaths.getOrNull(aiMesh.mMaterialIndex()) })
                }
            } catch (error: Throwable) {
                meshList.forEach { it.cleanup() }
                throw error
            }

            return meshList
        } finally {
            Assimp.aiReleaseImport(scene)
        }
    }

    private fun processMesh(aiMesh: AIMesh, materials: List<Vector3f>): Mesh {
        val vertices = ArrayList<Float>()
        val textures = ArrayList<Float>()
        val normals = ArrayList<Float>()
        val indices = ArrayList<Int>()

        val bufferPos = aiMesh.mVertices()
        val bufferNorm = aiMesh.mNormals()
        val bufferTex = aiMesh.mTextureCoords(PRIMARY_UV_CHANNEL)

        while (bufferPos.remaining() > 0) {
            val pos = bufferPos.get()
            vertices.add(pos.x())
            vertices.add(pos.y())
            vertices.add(pos.z())

            val norm = bufferNorm!!.get()
            normals.add(norm.x())
            normals.add(norm.y())
            normals.add(norm.z())

            if (bufferTex != null) {
                val tex = bufferTex.get()
                textures.add(tex.x())
                textures.add(tex.y())
            } else {
                textures.add(0.0f)
                textures.add(0.0f)
            }
        }

        val bufferFaces = aiMesh.mFaces()
        while (bufferFaces.remaining() > 0) {
            val face = bufferFaces.get()
            val bufferIndices = face.mIndices()
            while (bufferIndices.remaining() > 0) {
                indices.add(bufferIndices.get())
            }
        }

        val materialIdx = aiMesh.mMaterialIndex()
        val meshColor = if (materialIdx >= 0 && materialIdx < materials.size) {
            materials[materialIdx]
        } else {
            Vector3f(DEFAULT_COLOR_CHANNEL)
        }

        return Mesh(
            vertices.toFloatArray(),
            textures.toFloatArray(),
            normals.toFloatArray(),
            indices.toIntArray(),
            meshColor
        )
    }
}
