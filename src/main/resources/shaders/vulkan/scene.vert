#version 450
// Vulkan port of shaders/vertex.vert. Per-frame values live in the Frame uniform block.

layout(location = 0) in vec3 inPosition;
layout(location = 1) in vec2 inUv;
layout(location = 2) in vec3 inNormal;
layout(location = 0) out vec2 outUv;
layout(location = 1) out vec3 outNormal;
layout(location = 2) out vec3 outWorldPosition;

layout(set = 0, binding = 0, std140) uniform Frame {
    mat4 viewProjection;
    mat4 lightMatrix;
    vec4 viewPosition;
    ivec4 counts;          // x: light count, y: shadow light index (-1 for none)
    vec4 parameters;       // x: shadow bias, y: ambient
    vec4 lightPosition[8]; // w: 0 directional, 1 point
    vec4 lightDirection[8];// w: range
    vec4 lightColor[8];
    vec4 fogColor;
    vec4 fogRange;
} frame;

layout(push_constant) uniform Draw {
    mat4 model;
    vec4 tint;
    vec4 material;         // x: specular, y: shininess
} draw;

void main() {
    vec4 world = draw.model * vec4(inPosition, 1.0);
    gl_Position = frame.viewProjection * world;
    outUv = inUv;
    outNormal = transpose(inverse(mat3(draw.model))) * inNormal;
    outWorldPosition = world.xyz;
}
