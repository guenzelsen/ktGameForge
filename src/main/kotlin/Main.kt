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

        // 2. Tell the Camera to recalculate the aspect ratio
        camera.updateProjection(w, h)
    }

    // --- DATA SETUP ---
    // Cube Vertices (x, y, z)
    val vertices = floatArrayOf(
        // Front Face
        -0.5f,  0.5f,  0.5f, // 0 TL
        -0.5f, -0.5f,  0.5f, // 1 BL
         0.5f, -0.5f,  0.5f, // 2 BR
         0.5f,  0.5f,  0.5f, // 3 TR
        // Back Face
         0.5f,  0.5f, -0.5f, // 4 TL
         0.5f, -0.5f, -0.5f, // 5 BL
        -0.5f, -0.5f, -0.5f, // 6 BR
        -0.5f,  0.5f, -0.5f, // 7 TR
        // Top Face
        -0.5f,  0.5f, -0.5f, // 8 TL
        -0.5f,  0.5f,  0.5f, // 9 BL
         0.5f,  0.5f,  0.5f, // 10 BR
         0.5f,  0.5f, -0.5f, // 11 TR
        // Bottom Face
        -0.5f, -0.5f,  0.5f, // 12 TL
        -0.5f, -0.5f, -0.5f, // 13 BL
         0.5f, -0.5f, -0.5f, // 14 BR
         0.5f, -0.5f,  0.5f, // 15 TR
        // Right Face
         0.5f,  0.5f,  0.5f, // 16 TL
         0.5f, -0.5f,  0.5f, // 17 BL
         0.5f, -0.5f, -0.5f, // 18 BR
         0.5f,  0.5f, -0.5f, // 19 TR
        // Left Face
        -0.5f,  0.5f, -0.5f, // 20 TL
        -0.5f, -0.5f, -0.5f, // 21 BL
        -0.5f, -0.5f,  0.5f, // 22 BR
        -0.5f,  0.5f,  0.5f  // 23 TR
    )

    // Texture Coordinates (u, v)
    val textCoords = floatArrayOf(
        // Front
        0.0f, 1.0f,
        0.0f, 0.0f,
        1.0f, 0.0f,
        1.0f, 1.0f,
        // Back
        0.0f, 1.0f,
        0.0f, 0.0f,
        1.0f, 0.0f,
        1.0f, 1.0f,
        // Top
        0.0f, 1.0f,
        0.0f, 0.0f,
        1.0f, 0.0f,
        1.0f, 1.0f,
        // Bottom
        0.0f, 1.0f,
        0.0f, 0.0f,
        1.0f, 0.0f,
        1.0f, 1.0f,
        // Right
        0.0f, 1.0f,
        0.0f, 0.0f,
        1.0f, 0.0f,
        1.0f, 1.0f,
        // Left
        0.0f, 1.0f,
        0.0f, 0.0f,
        1.0f, 0.0f,
        1.0f, 1.0f
    )

    val normals = floatArrayOf(
        // Front Face (Normal points Z+)
        0.0f, 0.0f, 1.0f,  0.0f, 0.0f, 1.0f,  0.0f, 0.0f, 1.0f,  0.0f, 0.0f, 1.0f,
        // Back Face (Normal points Z-)
        0.0f, 0.0f, -1.0f, 0.0f, 0.0f, -1.0f, 0.0f, 0.0f, -1.0f, 0.0f, 0.0f, -1.0f,
        // Top Face (Normal points Y+)
        0.0f, 1.0f, 0.0f,  0.0f, 1.0f, 0.0f,  0.0f, 1.0f, 0.0f,  0.0f, 1.0f, 0.0f,
        // Bottom Face (Normal points Y-)
        0.0f, -1.0f, 0.0f, 0.0f, -1.0f, 0.0f, 0.0f, -1.0f, 0.0f, 0.0f, -1.0f, 0.0f,
        // Right Face (Normal points X+)
        1.0f, 0.0f, 0.0f,  1.0f, 0.0f, 0.0f,  1.0f, 0.0f, 0.0f,  1.0f, 0.0f, 0.0f,
        // Left Face (Normal points X-)
        -1.0f, 0.0f, 0.0f, -1.0f, 0.0f, 0.0f, -1.0f, 0.0f, 0.0f, -1.0f, 0.0f, 0.0f
    )

    // Indices
    val indices = intArrayOf(
        // Front
        0, 1, 2, 0, 2, 3,
        // Back
        4, 5, 6, 4, 6, 7,
        // Top
        8, 9, 10, 8, 10, 11,
        // Bottom
        12, 13, 14, 12, 14, 15,
        // Right
        16, 17, 18, 16, 18, 19,
        // Left
        20, 21, 22, 20, 22, 23
    )

    val cube = Mesh(vertices, textCoords, normals, indices)

    // Skybox Shaders
    val skyboxVertexSrc = File("src/main/resources/shaders/skyVertex.glsl").readText()
    val skyboxFragmentSrc = File("src/main/resources/shaders/skyFragment.glsl").readText()
    val skyboxPaths = listOf(
        "src/main/resources/textures/right.png",
        "src/main/resources/textures/left.png",
        "src/main/resources/textures/top.png",
        "src/main/resources/textures/bottom.png",
        "src/main/resources/textures/back.png",
        "src/main/resources/textures/front.png",
    )
    val skyboxTexture = SkyboxTexture(skyboxPaths)

    val skyboxShader = ShaderProgram(skyboxVertexSrc, skyboxFragmentSrc)
    skyboxShader.createUniform("uView")
    skyboxShader.createUniform("uProjection")
    skyboxShader.createUniform("skybox")

    // Create Shaders
    val vertexSrc = File("src/main/resources/shaders/vertex.glsl").readText()
    val fragSrc = File("src/main/resources/shaders/fragment.glsl").readText()

    val shader = ShaderProgram(vertexSrc, fragSrc)
    val texture = Texture("src/main/resources/textures/texture.png")

    // 1. Register the uniform
    shader.createUniform("uModel")
    shader.createUniform("uView")
    shader.createUniform("uProjection")
    shader.createUniform("texture1")
    shader.createUniform("uLightPos")
    shader.createUniform("uViewPos")

    // 2. Create a Matrix to handle the math
    val modelMatrix = Matrix4f()

    // Variable to track rotation
    var angle = 0.0f

    // Define a light source position (e.g., 2 meters up and to the right)
    val lightPos = Vector3f(1.2f, 1.0f, 2.0f)

    // Game Loop
    while (!window.shouldClose()) {
        // Toggle Wireframe Mode (Optional: helps you see the 2 triangles!)
        // glPolygonMode(GL_FRONT_AND_BACK, GL_LINE)

        // Clear screen
        glClearColor(0.1f, 0.1f, 0.2f, 1.0f)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)

        // --- 1. HANDLE INPUT ---
        handleInput(window, camera)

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
        texture.bind()

        // Update the Math
        angle += 0.01f // Speed of rotation
        // Reset matrix to identity (0,0,0), then rotate around Z axis
        modelMatrix.identity().rotateX(angle).rotateY(angle)

        // 4. Send the updated matrix to the GPU
        shader.setUniform("uModel", modelMatrix)
        shader.setUniform("uView", camera.getViewMatrix())
        shader.setUniform("uProjection", camera.getProjectionMatrix())
        shader.setUniform("texture1", 0)
        shader.setUniform("uLightPos", lightPos)
        shader.setUniform("uViewPos", camera.position)

        cube.render()
        shader.unbind()

        window.update()
    }

    // 4. Cleanup
    shader.cleanup()
    skyboxShader.cleanup()
    cube.cleanup()
    texture.cleanup()
    window.cleanup()
}

private fun handleInput(window: Window, camera: Camera) {
    val speed = 0.05f

    if (Input.isKeyPressed(GLFW_KEY_W)) camera.move(0f, 0f, -speed)
    if (Input.isKeyPressed(GLFW_KEY_S)) camera.move(0f, 0f, speed)

    if (Input.isKeyPressed(GLFW_KEY_A)) camera.move(-speed, 0f, 0f)
    if (Input.isKeyPressed(GLFW_KEY_D)) camera.move(speed, 0f, 0f)

    if (Input.isKeyPressed(GLFW_KEY_SPACE)) camera.move(0f, speed, 0f)
    if (Input.isKeyPressed(GLFW_KEY_LEFT_SHIFT)) camera.move(0f, -speed, 0f)

    // Update Mouse Look
    Input.updateMouse(window.handle, camera)
}