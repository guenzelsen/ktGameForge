#version 450
// Faces are _SRGB images written to an sRGB target, so texels pass through unchanged as in OpenGL.

layout(location = 0) in vec3 inDirection;
layout(location = 0) out vec4 outColor;
layout(set = 1, binding = 0) uniform samplerCube skybox;

void main() {
    outColor = texture(skybox, inDirection);
}
