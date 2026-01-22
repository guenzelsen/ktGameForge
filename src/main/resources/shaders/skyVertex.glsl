#version 330 core
layout (location = 0) in vec3 aPos;

out vec3 TexCoords;

uniform mat4 uProjection;
uniform mat4 uView;

void main() {
    TexCoords = aPos;
    // Important: We strip the translation from the View Matrix here!
    // The skybox rotates, but never moves position.
    vec4 pos = uProjection * mat4(mat3(uView)) * vec4(aPos, 1.0);
    gl_Position = pos.xyww; // Optimization: Puts depth at max (1.0)
}