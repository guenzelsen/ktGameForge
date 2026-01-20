import org.joml.Matrix4f
import org.lwjgl.opengl.GL11.*

fun main() {
    val window = Window("Kotlin Engine", 800, 600)
    window.init()

    // --- DATA SETUP ---
    val vertices = floatArrayOf(
        // Front Face
        -0.5f,  0.5f,  0.5f, // 0 Top Left Front
        -0.5f, -0.5f,  0.5f, // 1 Bottom Left Front
        0.5f, -0.5f,  0.5f, // 2 Bottom Right Front
        0.5f,  0.5f,  0.5f, // 3 Top Right Front
        // Back Face
        -0.5f,  0.5f, -0.5f, // 4 Top Left Back
        -0.5f, -0.5f, -0.5f, // 5 Bottom Left Back
        0.5f, -0.5f, -0.5f, // 6 Bottom Right Back
        0.5f,  0.5f, -0.5f  // 7 Top Right Back
    )

// Connect the dots (Counter-Clockwise order)
    val indices = intArrayOf(
        // Front Face
        0, 1, 3, 3, 1, 2,
        // Top Face
        4, 0, 3, 3, 7, 4, // Note: Indices might need tweaking depending on winding order
        // Bottom Face
        1, 5, 2, 2, 5, 6,
        // Left Face
        4, 5, 0, 0, 5, 1,
        // Right Face
        3, 2, 6, 6, 7, 3,
        // Back Face
        7, 6, 5, 5, 4, 7
    )

    val quad = Mesh(vertices, indices)

    // Create Shaders
    val vertexSrc =
        """
        #version 330 core
        layout (location = 0) in vec3 aPos;
        
        uniform mat4 uModel;
        uniform mat4 uView;      
        uniform mat4 uProjection;
        
        out vec3 vColor; // Output to Fragment Shader
    
        void main() {
            gl_Position = uProjection * uView * uModel * vec4(aPos, 1.0);
            // Map position (-0.5 to 0.5) to color (0.0 to 1.0)
            vColor = aPos + 0.5; 
        }
        """.trimIndent()

    val fragSrc =
        """
        #version 330 core
        in vec3 vColor; // Input from Vertex Shader
        out vec4 FragColor;
        
        void main() {
            FragColor = vec4(vColor, 1.0); 
        }
        """.trimIndent()

    val shader = ShaderProgram(vertexSrc, fragSrc)

    // 1. Register the uniform
    shader.createUniform("uModel")
    shader.createUniform("uView")
    shader.createUniform("uProjection")
    // 2. Create a Matrix to handle the math
    val modelMatrix = Matrix4f()
    val viewMatrix = Matrix4f()
    val projectionMatrix = Matrix4f()

    // Variable to track rotation
    var angle = 0.0f

    // Game Loop
    while (!window.shouldClose()) {
        // Toggle Wireframe Mode (Optional: helps you see the 2 triangles!)
        //glPolygonMode(GL_FRONT_AND_BACK, GL_LINE)

        // Clear screen
        glClearColor(0.1f, 0.1f, 0.2f, 1.0f)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)

        // Render
        shader.bind()

        // 1. VIEW MATRIX (The Camera)
        // "Move the camera back 3 units".
        // In 3D math, moving camera BACK = moving world FORWARD (negative Z becomes positive translation).
        // But JOML's helper makes this easy:
        viewMatrix.identity().translate(0.0f, 0.0f, -3.0f)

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
        shader.setUniform("uView", viewMatrix)
        shader.setUniform("uProjection", projectionMatrix)

        quad.render()
        shader.unbind()

        window.update()
    }

    // 4. Cleanup
    shader.cleanup()
    quad.cleanup()
    window.cleanup()
}
