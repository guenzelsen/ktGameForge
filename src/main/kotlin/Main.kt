import org.joml.Matrix4f
import org.lwjgl.opengl.GL11.*

fun main() {
    val window = Window("Kotlin Engine", 800, 600)
    window.init()

    // --- DATA SETUP ---
    val vertices = floatArrayOf(
        // Front Face (Z+)
        -0.5f,  0.5f,  0.5f, // 0. Top-Left
        -0.5f, -0.5f,  0.5f, // 1. Bottom-Left
        0.5f, -0.5f,  0.5f, // 2. Bottom-Right
        0.5f,  0.5f,  0.5f, // 3. Top-Right

        // Back Face (Z-)
        0.5f,  0.5f, -0.5f, // 4. Top-Left (as seen from back)
        0.5f, -0.5f, -0.5f, // 5. Bottom-Left
        -0.5f, -0.5f, -0.5f, // 6. Bottom-Right
        -0.5f,  0.5f, -0.5f, // 7. Top-Right

        // Top Face (Y+)
        -0.5f,  0.5f, -0.5f, // 8. Top-Left
        -0.5f,  0.5f,  0.5f, // 9. Bottom-Left
        0.5f,  0.5f,  0.5f, // 10. Bottom-Right
        0.5f,  0.5f, -0.5f, // 11. Top-Right

        // Bottom Face (Y-)
        -0.5f, -0.5f,  0.5f, // 12. Top-Left
        -0.5f, -0.5f, -0.5f, // 13. Bottom-Left
        0.5f, -0.5f, -0.5f, // 14. Bottom-Right
        0.5f, -0.5f,  0.5f, // 15. Top-Right

        // Right Face (X+)
        0.5f,  0.5f, -0.5f, // 16. Top-Left
        0.5f, -0.5f, -0.5f, // 17. Bottom-Left
        0.5f, -0.5f,  0.5f, // 18. Bottom-Right
        0.5f,  0.5f,  0.5f, // 19. Top-Right

        // Left Face (X-)
        -0.5f,  0.5f,  0.5f, // 20. Top-Left
        -0.5f, -0.5f,  0.5f, // 21. Bottom-Left
        -0.5f, -0.5f, -0.5f, // 22. Bottom-Right
        -0.5f,  0.5f, -0.5f  // 23. Top-Right
    )

    // --- 2. TEXTURE COORDS (Matches the TL, BL, BR, TR pattern) ---
    val txtCoords = floatArrayOf(
        // We repeat this block 6 times (once per face)
        0.0f, 0.0f,  0.0f, 1.0f,  1.0f, 1.0f,  1.0f, 0.0f, // Front
        0.0f, 0.0f,  0.0f, 1.0f,  1.0f, 1.0f,  1.0f, 0.0f, // Back
        0.0f, 0.0f,  0.0f, 1.0f,  1.0f, 1.0f,  1.0f, 0.0f, // Top
        0.0f, 0.0f,  0.0f, 1.0f,  1.0f, 1.0f,  1.0f, 0.0f, // Bottom
        0.0f, 0.0f,  0.0f, 1.0f,  1.0f, 1.0f,  1.0f, 0.0f, // Right
        0.0f, 0.0f,  0.0f, 1.0f,  1.0f, 1.0f,  1.0f, 0.0f  // Left
    )

    // --- 3. INDICES (Standard Quad Logic) ---
    // Connects 0->1->2 (First Triangle) and 0->2->3 (Second Triangle)
    // Offset by +4 for every new face
    val indices = intArrayOf(
        0, 1, 2, 0, 2, 3,       // Front
        4, 5, 6, 4, 6, 7,       // Back
        8, 9, 10, 8, 10, 11,    // Top
        12, 13, 14, 12, 14, 15, // Bottom
        16, 17, 18, 16, 18, 19, // Right
        20, 21, 22, 20, 22, 23  // Left
    )

    val cube = Mesh(vertices, txtCoords, indices)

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
            
            uniform sampler2D texture1; // <--- Represents our Image
            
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
        texture.bind()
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
