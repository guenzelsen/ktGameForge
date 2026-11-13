#version 450

layout(location = 0) in vec3 inPosition;
layout(location = 1) in vec2 inUv;
layout(location = 2) in vec3 inNormal;
layout(location = 0) out vec2 outUv;
layout(location = 1) out float outBrightness;

layout(push_constant) uniform CameraTransform {
    mat4 mvp;
    vec4 tint;
    vec4 lightDirection;
    vec4 lightColorAmbient;
} cameraTransform;

void main() {
    gl_Position = cameraTransform.mvp * vec4(inPosition, 1.0);
    outUv = inUv;
    outBrightness = length(inNormal) > 0.0
        ? max(dot(normalize(inNormal), normalize(-cameraTransform.lightDirection.xyz)), 0.0)
        : 0.0;
}
