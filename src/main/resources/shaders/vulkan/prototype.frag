#version 450

layout(location = 0) in vec2 inUv;
layout(location = 1) in float inBrightness;
layout(location = 0) out vec4 outColor;
layout(set = 0, binding = 0) uniform sampler2D diffuseTexture;
layout(push_constant) uniform CameraTransform {
    mat4 mvp;
    vec4 tint;
    vec4 lightDirection;
    vec4 lightColorAmbient;
} material;

void main() {
    vec3 illumination = vec3(material.lightColorAmbient.a)
        + material.lightColorAmbient.rgb * inBrightness;
    outColor = texture(diffuseTexture, inUv) * material.tint * vec4(illumination, 1.0);
}
