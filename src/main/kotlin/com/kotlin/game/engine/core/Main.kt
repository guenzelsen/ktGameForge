package com.kotlin.game.engine.core

import com.kotlin.game.engine.data.CubeData
import com.kotlin.game.engine.graphics.Camera
import com.kotlin.game.engine.graphics.Mesh
import com.kotlin.game.engine.graphics.ShaderProgram
import com.kotlin.game.engine.graphics.SkyboxTexture
import com.kotlin.game.engine.graphics.Texture
import com.kotlin.game.engine.graphics.loadShader
import com.kotlin.game.engine.io.ModelLoader
import org.joml.Matrix4f
import org.joml.Vector3f
import org.lwjgl.glfw.GLFW.*
import org.lwjgl.opengl.GL11.*
import java.io.File

fun main() {
    val window = Window("Kotlin Engine", 800, 600)
    window.init()
    Input.init(window.handle)
    val camera = Camera(800, 600)
    glfwSetFramebufferSizeCallback(window.handle) { _, w, h ->
        // 1. Update OpenGL Viewport
        glViewport(0, 0, w, h)

        // 2. Tell the com.kotlin.game.engine.graphics.Camera to recalculate the aspect ratio
        camera.updateProjection(w, h)
    }

    val cube = Mesh(CubeData.vertices, CubeData.textCoords, CubeData.normals, CubeData.indices)
    val modelMeshes = ModelLoader.loadModel("src/main/resources/models/cactus_tall.obj")

    // Skybox Shaders
    val skyboxPaths = listOf(
        "src/main/resources/textures/right.png",
        "src/main/resources/textures/left.png",
        "src/main/resources/textures/top.png",
        "src/main/resources/textures/bottom.png",
        "src/main/resources/textures/back.png",
        "src/main/resources/textures/front.png",
    )
    val skyboxTexture = SkyboxTexture(skyboxPaths)

    val skyboxShader = ShaderProgram(
        loadShader("skyVertex.vert"),
        loadShader("skyFragment.frag")
    )
    skyboxShader.createUniform("uView")
    skyboxShader.createUniform("uProjection")
    skyboxShader.createUniform("skybox")

    // Create Shaders
    val shader = ShaderProgram(
        loadShader("vertex.vert"),
        loadShader("fragment.frag")
    )
    val whiteTexture = Texture("src/main/resources/textures/white.png")
    val texture = Texture("src/main/resources/textures/texture.png")

    // 1. Register the uniform
    shader.createUniform("uModel")
    shader.createUniform("uView")
    shader.createUniform("uProjection")
    shader.createUniform("texture1")
    shader.createUniform("uLightPos")
    shader.createUniform("uViewPos")
    shader.createUniform("uColor")

    // 2. Create a Matrix to handle the math
    val modelMatrix = Matrix4f()

    // Variable to track rotation
    var angle = 0.0f

    // Define a light source position (e.g., 2 meters up and to the right)
    val lightPos = Vector3f(1.2f, 1.0f, 2.0f)

    // Game Loop
    var frameCount = 0
    var lastTime = glfwGetTime()
    var timer = lastTime
    var deltaTime: Float
    while (!window.shouldClose()) {
        val currentTime = glfwGetTime()
        frameCount++
        if (currentTime - timer >= 1.0) {
            glfwSetWindowTitle(window.handle, "Kotlin Engine - FPS: $frameCount")
            frameCount = 0
            timer = currentTime
        }
        deltaTime = (currentTime - lastTime).toFloat()
        lastTime = currentTime
        // Toggle Wireframe Mode (Optional: helps you see the 2 triangles!)
        // glPolygonMode(GL_FRONT_AND_BACK, GL_LINE)

        // Clear screen
        glClearColor(0.1f, 0.1f, 0.2f, 1.0f)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)

        // --- 1. HANDLE INPUT ---
        val speed = 2.5f * deltaTime

        if (Input.isKeyPressed(GLFW_KEY_W)) camera.move(0f, 0f, -speed)
        if (Input.isKeyPressed(GLFW_KEY_S)) camera.move(0f, 0f, speed)

        if (Input.isKeyPressed(GLFW_KEY_A)) camera.move(-speed, 0f, 0f)
        if (Input.isKeyPressed(GLFW_KEY_D)) camera.move(speed, 0f, 0f)

        if (Input.isKeyPressed(GLFW_KEY_SPACE)) camera.move(0f, speed, 0f)
        if (Input.isKeyPressed(GLFW_KEY_LEFT_SHIFT)) camera.move(0f, -speed, 0f)

        // Update Mouse Look
        Input.updateMouse(window.handle, camera)

        // --- 2. RENDER ---
        // --- RENDER SKYBOX START ---
        glDepthMask(false)
        glDepthFunc(GL_LEQUAL)
        glDisable(GL_CULL_FACE)

        skyboxShader.bind()
        skyboxShader.setUniform("uProjection", camera.getProjectionMatrix())

        // Stripping translation is handled in Shader logic "mat4(mat3(uView))"
        // So just passing the normal view matrix is fine with that shader code!
        skyboxShader.setUniform("uView", camera.getViewMatrix())

        skyboxTexture.bind()
        cube.render()

        skyboxShader.unbind()

        glEnable(GL_CULL_FACE)
        glDepthFunc(GL_LESS)
        glDepthMask(true)
        // --- RENDER SKYBOX END ---

        shader.bind()

        // Update the Math
        val rotationSpeed = 1.0f
        angle += rotationSpeed * deltaTime
        // Reset matrix to identity (0,0,0), then rotate around Z axis
        modelMatrix.identity().rotateX(angle).rotateY(angle)

        // 4. Send the updated matrix to the GPU
        shader.setUniform("uModel", modelMatrix)
        shader.setUniform("uView", camera.getViewMatrix())
        shader.setUniform("uProjection", camera.getProjectionMatrix())
        // shader.setUniform("texture1", 0)
        shader.setUniform("uLightPos", lightPos)
        shader.setUniform("uViewPos", camera.position)

        modelMeshes.forEach { mesh ->
            shader.setUniform("uColor", mesh.color)
            whiteTexture.bind()
            mesh.render()
        }
        shader.unbind()

        window.update()
    }

    // 4. Cleanup
    shader.cleanup()
    skyboxShader.cleanup()
    cube.cleanup()
    modelMeshes.forEach { it.cleanup() }
    texture.cleanup()
    whiteTexture.cleanup()
    window.cleanup()
}
