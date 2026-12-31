#version 450

layout(location = 0) out vec4 outColor;

layout(push_constant) uniform Draw {
    mat4 model;
    vec4 offset;
    vec4 color;
} draw;

void main() {
    outColor = draw.color;
}
