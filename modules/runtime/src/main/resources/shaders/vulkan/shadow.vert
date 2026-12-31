#version 450
// Depth-only directional shadow pass; Vulkan port of shaders/shadow.vert.

layout(location = 0) in vec3 inPosition;

layout(set = 0, binding = 0, std140) uniform Frame {
    mat4 viewProjection;
    mat4 lightMatrix;
} frame;

layout(push_constant) uniform Draw {
    mat4 model;
} draw;

void main() {
    gl_Position = frame.lightMatrix * draw.model * vec4(inPosition, 1.0);
}
