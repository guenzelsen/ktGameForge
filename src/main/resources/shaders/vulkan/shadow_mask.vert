#version 450
// Shadow pass for masked surfaces; Vulkan port of the cut-out half of shaders/shadow.vert.

layout(location = 0) in vec3 inPosition;
layout(location = 1) in vec2 inUv;
layout(location = 0) out vec2 outUv;

layout(set = 0, binding = 0, std140) uniform Frame {
    mat4 viewProjection;
    mat4 lightMatrix;
} frame;

layout(push_constant) uniform Draw {
    mat4 model;
} draw;

void main() {
    outUv = inUv;
    gl_Position = frame.lightMatrix * draw.model * vec4(inPosition, 1.0);
}
