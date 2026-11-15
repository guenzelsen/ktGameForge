#version 450
// Vulkan port of shaders/skyVertex.vert. The push-constant matrix is projection × rotation-only view.

layout(location = 0) in vec3 inPosition;
layout(location = 0) out vec3 outDirection;

layout(push_constant) uniform Draw {
    mat4 skyViewProjection;
} draw;

void main() {
    outDirection = inPosition;
    gl_Position = (draw.skyViewProjection * vec4(inPosition, 1.0)).xyww;
}
