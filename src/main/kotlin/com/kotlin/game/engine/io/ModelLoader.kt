package com.kotlin.game.engine.io

import com.kotlin.game.engine.graphics.Mesh
import org.joml.Vector3f
import org.lwjgl.assimp.AIColor4D
import org.lwjgl.assimp.AIMaterial
import org.lwjgl.assimp.AIString
import org.lwjgl.assimp.AIMesh
import org.lwjgl.assimp.Assimp
import java.io.File

object ModelLoader {

    fun loadModel(filePath: String): List<Mesh> {
        val file = File(filePath)
        if (!file.exists()) {
            throw RuntimeException("Model file not found: $filePath")
        }

        // 1. IMPORT THE FILE
        // Flags:
        // - Triangulate: Turn squares/polygons into triangles (GPU needs this)
        // - FlipUVs: Fix texture upside-down issue
        // - GenNormals: If the file has no normals, calculate them for lighting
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

            // Loop through all materials in the .mtl file
            for (i in 0 until materialCount) {
                val material = AIMaterial.create(scene.mMaterials()!!.get(i))

                // Allocate a buffer to hold the color data
                val texturePath = AIString.create()
                val textureResult = Assimp.aiGetMaterialTexture(material, Assimp.aiTextureType_DIFFUSE, 0, texturePath,
                    null as java.nio.IntBuffer?, null, null, null, null, null)
                texturePaths.add(if (textureResult == Assimp.aiReturn_SUCCESS) texturePath.dataString() else null)
                val colorWrapper = AIColor4D.create()

                // "Get Material Color" - looking for Diffuse Color (Target, 0, 0, Output)
                val result = Assimp.aiGetMaterialColor(
                    material,
                    Assimp.AI_MATKEY_COLOR_DIFFUSE,
                    Assimp.aiTextureType_NONE,
                    0,
                    colorWrapper
                )

                if (result == 0) { // 0 means Success in Assimp
                    materials.add(Vector3f(colorWrapper.r(), colorWrapper.g(), colorWrapper.b()))
                } else {
                    materials.add(Vector3f(1.0f, 1.0f, 1.0f)) // Default to White if missing
                }
            }

            // 2. PROCESS ALL MESHES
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

        // A. Extract Vertices, Normals, UVs
        val bufferPos = aiMesh.mVertices()
        val bufferNorm = aiMesh.mNormals()
        val bufferTex = aiMesh.mTextureCoords(0) // UV Channel 0

        while (bufferPos.remaining() > 0) {
            val pos = bufferPos.get()
            vertices.add(pos.x())
            vertices.add(pos.y())
            vertices.add(pos.z())

            val norm = bufferNorm!!.get()
            normals.add(norm.x())
            normals.add(norm.y())
            normals.add(norm.z())

            // Assimp supports multiple UV channels, we only care about the first one
            if (bufferTex != null) {
                val tex = bufferTex.get()
                textures.add(tex.x())
                textures.add(tex.y())
            } else {
                textures.add(0.0f)
                textures.add(0.0f)
            }
        }

        // B. Extract Indices (Faces)
        val bufferFaces = aiMesh.mFaces()
        while (bufferFaces.remaining() > 0) {
            val face = bufferFaces.get()
            // Assume triangles because we used aiProcess_Triangulate
            val bufferIndices = face.mIndices()
            while (bufferIndices.remaining() > 0) {
                indices.add(bufferIndices.get())
            }
        }

        val materialIdx = aiMesh.mMaterialIndex()
        val meshColor = if (materialIdx >= 0 && materialIdx < materials.size) {
            materials[materialIdx]
        } else {
            Vector3f(1.0f, 1.0f, 1.0f) // Default White
        }

        // Convert lists to primitive arrays for our com.kotlin.game.engine.graphics.Mesh class
        return Mesh(
            vertices.toFloatArray(),
            textures.toFloatArray(),
            normals.toFloatArray(),
            indices.toIntArray(),
            meshColor
        )
    }
}
