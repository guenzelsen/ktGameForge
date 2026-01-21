import org.joml.Matrix4f
import org.lwjgl.glfw.GLFW.*
import org.lwjgl.opengl.GL11.*

fun main() {
    val window = Window("Kotlin Engine", 800, 600)
    window.init()
    Input.init(window.handle)
    val camera = Camera()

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

    val cube = Mesh(vertices, textCoords, indices)

    // Create Shaders
    val vertexSrc =
        """
            #version 330 core
            layout (location = 0) in vec3 aPos;
            layout (location = 1) in vec2 aTexCoord;
            
            uniform mat4 uModel;
            uniform mat4 uView;      
            uniform mat4 uProjection;
            
            out vec2 vTexCoord; // Output to Fragment Shader
        
            void main() {
                gl_Position = uProjection * uView * uModel * vec4(aPos, 1.0);
                vTexCoord = aTexCoord;
            }
        """.trimIndent()

    val fragSrc =
        """
            #version 330 core
            in vec2 vTexCoord;
            out vec4 FragColor;
            
            uniform sampler2D texture1;
            
            void main() {
                FragColor = texture(texture1, vTexCoord);
            }
        """.trimIndent()

    val shader = ShaderProgram(vertexSrc, fragSrc)
    val texture = Texture("src\\main\\resources\\texture.png")

    // 1. Register the uniform
    shader.createUniform("uModel")
    shader.createUniform("uView")
    shader.createUniform("uProjection")
    shader.createUniform("texture1")
    // 2. Create a Matrix to handle the math
    val modelMatrix = Matrix4f()
    val projectionMatrix = Matrix4f()

    // Variable to track rotation
    var angle = 0.0f

    // Game Loop
    while (!window.shouldClose()) {
        // Toggle Wireframe Mode (Optional: helps you see the 2 triangles!)
        // glPolygonMode(GL_FRONT_AND_BACK, GL_LINE)

        // Clear screen
        glClearColor(0.1f, 0.1f, 0.2f, 1.0f)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)

        // --- 1. HANDLE INPUT ---
        val speed = 0.05f

        // Move Forward/Back
        if (Input.isKeyPressed(GLFW_KEY_W)) camera.move(0f, 0f, -speed)
        if (Input.isKeyPressed(GLFW_KEY_S)) camera.move(0f, 0f, speed)

        // Strafe Left/Right
        if (Input.isKeyPressed(GLFW_KEY_A)) camera.move(-speed, 0f, 0f)
        if (Input.isKeyPressed(GLFW_KEY_D)) camera.move(speed, 0f, 0f)

        // Fly Up/Down (Space/Shift)
        if (Input.isKeyPressed(GLFW_KEY_SPACE)) camera.move(0f, speed, 0f)
        if (Input.isKeyPressed(GLFW_KEY_LEFT_SHIFT)) camera.move(0f, -speed, 0f)

        // --- 2. RENDER ---
        shader.bind()
        
        // Set texture unit 0
        shader.setUniform("texture1", 0)

        texture.bind()

        // 2. PROJECTION MATRIX (The Lens)
        // Fovy: Field of View (60 degrees converted to radians)
        // Aspect: Width / Height (800/600) - fixes the "squashed" look
        // ZNear: 0.01f (Don't draw things closer than this)
        // ZFar: 1000.0f (Don't draw things further than this)
        projectionMatrix.identity().setPerspective(Math.toRadians(60.0).toFloat(), 800f/600f, 0.01f, 1000.0f)
        // Update the Math
        angle += 0.01f // Speed of rotation
        // Reset matrix to identity (0,0,0), then rotate around Z axis
        modelMatrix.identity().rotateX(angle).rotateY(angle)

        // 4. Send the updated matrix to the GPU
        shader.setUniform("uModel", modelMatrix)
        shader.setUniform("uView", camera.getViewMatrix())
        shader.setUniform("uProjection", projectionMatrix)

        cube.render()
        shader.unbind()

        window.update()
    }

    // 4. Cleanup
    shader.cleanup()
    cube.cleanup()
    texture.cleanup()
    window.cleanup()
}
