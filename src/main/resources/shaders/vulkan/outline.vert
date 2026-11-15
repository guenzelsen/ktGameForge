#version 450
// Vulkan port of shaders/selection.vert: offsets the silhouette in clip space.

layout(location = 0) in vec3 inPosition;

layout(set = 0, binding = 0, std140) uniform Frame {
    mat4 viewProjection;
} frame;

layout(push_constant) uniform Draw {
    mat4 model;
    vec4 offset;
} draw;

void main() {
    gl_Position = frame.viewProjection * draw.model * vec4(inPosition, 1.0);
    gl_Position.xy += draw.offset.xy * gl_Position.w;
}
