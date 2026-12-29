#version 450
// Cuts the holes of masked surfaces out of their shadows; Vulkan port of shaders/shadow.frag.

layout(location = 0) in vec2 inUv;

layout(set = 1, binding = 0) uniform sampler2D diffuseTexture;

layout(push_constant) uniform Draw {
    mat4 model;
    vec4 tint;            // a: opacity
    vec4 material;        // w: alpha cutoff
} draw;

void main() {
    float alpha = texture(diffuseTexture, inUv).a * draw.tint.a;
    if (alpha < draw.material.w) discard;
}
