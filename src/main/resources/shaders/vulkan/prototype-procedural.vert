#version 450

layout(location = 0) out vec2 outUv;

layout(push_constant) uniform CameraTransform {
    mat4 mvp;
} cameraTransform;

const vec3 POSITIONS[6] = vec3[6](
    vec3(-1.0, -1.0, 0.0), vec3(1.0, -1.0, 0.0), vec3(1.0, 1.0, 0.0),
    vec3(-1.0, -1.0, 0.0), vec3(1.0, 1.0, 0.0), vec3(-1.0, 1.0, 0.0)
);
const vec2 UVS[6] = vec2[6](
    vec2(0.0, 1.0), vec2(1.0, 1.0), vec2(1.0, 0.0),
    vec2(0.0, 1.0), vec2(1.0, 0.0), vec2(0.0, 0.0)
);

void main() {
    gl_Position = cameraTransform.mvp * vec4(POSITIONS[gl_VertexIndex], 1.0);
    outUv = UVS[gl_VertexIndex];
}
