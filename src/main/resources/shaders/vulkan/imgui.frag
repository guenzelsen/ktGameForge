#version 450

// True when the swapchain format encodes linear output to sRGB in hardware.
layout(constant_id = 0) const bool OUTPUT_IS_SRGB = true;

layout(location = 0) in vec2 inUv;
layout(location = 1) in vec4 inColor;
layout(location = 0) out vec4 outColor;
layout(set = 0, binding = 0) uniform sampler2D imageTexture;

vec3 toLinear(vec3 c) { return mix(c / 12.92, pow((c + 0.055) / 1.055, vec3(2.4)), step(vec3(0.04045), c)); }
vec3 toSrgb(vec3 c) { return mix(c * 12.92, 1.055 * pow(c, vec3(1.0 / 2.4)) - 0.055, step(vec3(0.0031308), c)); }

void main() {
    // ImGui style colours are authored in sRGB; sampled sRGB images already decode to linear.
    vec4 color = vec4(toLinear(inColor.rgb), inColor.a) * texture(imageTexture, inUv);
    outColor = OUTPUT_IS_SRGB ? color : vec4(toSrgb(color.rgb), color.a);
}
