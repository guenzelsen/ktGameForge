#version 450
// Vulkan port of shaders/fragment.frag. Textures are _SRGB images and the target is an sRGB attachment,
// so sampling and output conversion happen in hardware; only the tint is decoded here.

layout(location = 0) in vec2 inUv;
layout(location = 1) in vec3 inNormal;
layout(location = 2) in vec3 inWorldPosition;
layout(location = 0) out vec4 outColor;

layout(set = 0, binding = 0, std140) uniform Frame {
    mat4 viewProjection;
    mat4 lightMatrix;
    vec4 viewPosition;
    ivec4 counts;
    vec4 parameters;
    vec4 lightPosition[8];
    vec4 lightDirection[8];
    vec4 lightColor[8];
    vec4 fogColor;
    vec4 fogRange;
} frame;
layout(set = 0, binding = 1) uniform sampler2D shadowMap;
layout(set = 1, binding = 0) uniform sampler2D diffuseTexture;
layout(set = 2, binding = 0) uniform sampler2D normalTexture;

layout(push_constant) uniform Draw {
    mat4 model;
    vec4 tint;
    vec4 material;        // x: specular, y: shininess, z: 1 when a normal map is bound,
                          // w: alpha cutoff of a masked surface, negative for a blended one, else 0
} draw;                   // tint.a: opacity

vec3 toLinear(vec3 c) { return mix(c / 12.92, pow((c + 0.055) / 1.055, vec3(2.4)), step(vec3(0.04045), c)); }

float shadowFactor(vec3 normal, vec3 direction) {
    vec4 light = frame.lightMatrix * vec4(inWorldPosition, 1.0);
    vec3 p = light.xyz / light.w;
    // Vulkan clip depth is already [0, 1]; only xy map from [-1, 1].
    p.xy = p.xy * 0.5 + 0.5;
    if (p.z < 0.0 || p.z > 1.0 || any(lessThan(p.xy, vec2(0.0))) || any(greaterThan(p.xy, vec2(1.0)))) return 1.0;
    vec2 texel = 1.0 / vec2(textureSize(shadowMap, 0));
    float bias = max(frame.parameters.x * (1.0 - dot(normal, direction)), frame.parameters.x * 0.2);
    float visibility = 0.0;
    for (int x = -1; x <= 1; ++x) for (int y = -1; y <= 1; ++y)
        visibility += p.z - bias <= texture(shadowMap, p.xy + vec2(x, y) * texel).r ? 1.0 : 0.0;
    return visibility / 9.0;
}

// Perturbs [n] with a tangent-space normal using screen-space derivatives, so meshes need no tangent attribute.
vec3 applyNormalMap(vec3 n) {
    vec3 mapped = texture(normalTexture, inUv).xyz * 2.0 - 1.0;
    vec3 dp1 = dFdx(inWorldPosition);
    vec3 dp2 = dFdy(inWorldPosition);
    vec2 duv1 = dFdx(inUv);
    vec2 duv2 = dFdy(inUv);
    vec3 dp2perp = cross(dp2, n);
    vec3 dp1perp = cross(n, dp1);
    vec3 t = dp2perp * duv1.x + dp1perp * duv2.x;
    vec3 b = dp2perp * duv1.y + dp1perp * duv2.y;
    // The frame comes out negated when screen y runs against the surface, as with Vulkan's downward y.
    float handedness = dot(dp1, dp2perp) < 0.0 ? -1.0 : 1.0;
    float scale = handedness * inversesqrt(max(max(dot(t, t), dot(b, b)), 1e-12));
    return normalize(mat3(t * scale, b * scale, n) * mapped);
}

void main() {
    vec4 texel = texture(diffuseTexture, inUv);
    float alpha = texel.a * draw.tint.a;
    vec3 albedo = texel.rgb * toLinear(draw.tint.rgb);
    vec3 normal = normalize(inNormal);
    if (draw.material.z > 0.5) normal = applyNormalMap(normal);
    vec3 viewDir = normalize(frame.viewPosition.xyz - inWorldPosition);
    vec3 result = albedo * frame.parameters.y;
    for (int i = 0; i < frame.counts.x; ++i) {
        bool directional = frame.lightPosition[i].w == 0.0;
        vec3 delta = frame.lightPosition[i].xyz - inWorldPosition;
        float distance = length(delta);
        vec3 direction = directional ? normalize(-frame.lightDirection[i].xyz) : delta / max(distance, 0.0001);
        float attenuation = directional ? 1.0 : pow(max(1.0 - distance / frame.lightDirection[i].w, 0.0), 2.0);
        float diffuse = max(dot(normal, direction), 0.0);
        float spec = diffuse > 0.0
            ? pow(max(dot(viewDir, reflect(-direction, normal)), 0.0), draw.material.y) * draw.material.x : 0.0;
        float visibility = i == frame.counts.y ? shadowFactor(normal, direction) : 1.0;
        result += (albedo * diffuse + vec3(spec)) * frame.lightColor[i].rgb * attenuation * visibility;
    }
    if (frame.fogColor.w > 0.5) {
        // Fog is blended in linear space; the sRGB attachment encodes the result.
        float fogFactor = clamp((length(frame.viewPosition.xyz - inWorldPosition) - frame.fogRange.x)
            / max(frame.fogRange.y - frame.fogRange.x, 0.0001), 0.0, 1.0);
        result = mix(result, toLinear(frame.fogColor.rgb), fogFactor);
    }
    // Discarding after all sampling keeps the screen-space derivatives of neighbouring pixels valid.
    if (draw.material.w > 0.0 && alpha < draw.material.w) discard;
    outColor = vec4(clamp(result, 0.0, 1.0), draw.material.w < 0.0 ? alpha : 1.0);
}
