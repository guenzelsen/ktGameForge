#version 330 core
in vec2 vTexCoord;
in vec3 vNormal;
in vec3 vFragPos;
out vec4 FragColor;
uniform sampler2D texture1;
uniform sampler2D uShadow;
uniform sampler2D uNormalMap;
uniform int uHasNormalMap;
uniform vec3 uColor;
uniform vec3 uViewPos;
uniform float uSpecular;
uniform float uShininess;
uniform int uLightCount;
uniform vec3 uLightPosition[8];
uniform vec3 uLightColor[8];
uniform vec3 uLightDirection[8];
uniform float uLightRange[8];
uniform int uLightKind[8];
uniform int uShadowLight;
uniform mat4 uLightMatrix;
uniform float uShadowBias;
uniform int uFogEnabled;
uniform vec3 uFogColor;
uniform float uFogStart;
uniform float uFogEnd;
uniform float uOpacity;
uniform float uAlphaCutoff; // above 0 for masked surfaces
uniform int uBlended;

vec3 toLinear(vec3 c) { return mix(c / 12.92, pow((c + 0.055) / 1.055, vec3(2.4)), step(vec3(0.04045), c)); }
float shadowFactor(vec3 normal, vec3 direction) {
    vec4 light = uLightMatrix * vec4(vFragPos, 1.0);
    vec3 p = light.xyz / light.w * 0.5 + 0.5;
    if (p.z < 0.0 || p.z > 1.0 || any(lessThan(p.xy, vec2(0.0))) || any(greaterThan(p.xy, vec2(1.0)))) return 1.0;
    vec2 texel = 1.0 / vec2(textureSize(uShadow, 0));
    float bias = max(uShadowBias * (1.0 - dot(normal, direction)), uShadowBias * 0.2);
    float visibility = 0.0;
    for (int x = -1; x <= 1; ++x) for (int y = -1; y <= 1; ++y)
        visibility += p.z - bias <= texture(uShadow, p.xy + vec2(x,y) * texel).r ? 1.0 : 0.0;
    return visibility / 9.0;
}
// Perturbs [n] with a tangent-space normal using screen-space derivatives, so meshes need no tangent attribute.
vec3 applyNormalMap(vec3 n) {
    vec3 mapped = texture(uNormalMap, vTexCoord).xyz * 2.0 - 1.0;
    vec3 dp1 = dFdx(vFragPos);
    vec3 dp2 = dFdy(vFragPos);
    vec2 duv1 = dFdx(vTexCoord);
    vec2 duv2 = dFdy(vTexCoord);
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
    // Textures are sampled as sRGB and editor colors are decoded here; all light arithmetic is linear.
    vec4 texel = texture(texture1, vTexCoord);
    float alpha = texel.a * uOpacity;
    vec3 albedo = texel.rgb * toLinear(uColor);
    vec3 normal = normalize(vNormal);
    if (uHasNormalMap != 0) normal = applyNormalMap(normal);
    vec3 viewDir = normalize(uViewPos - vFragPos);
    vec3 result = albedo * 0.12;
    for (int i = 0; i < uLightCount; ++i) {
        vec3 delta = uLightPosition[i] - vFragPos;
        float distance = length(delta);
        vec3 direction = uLightKind[i] == 0 ? normalize(-uLightDirection[i]) : delta / max(distance, 0.0001);
        float attenuation = uLightKind[i] == 0 ? 1.0 : pow(max(1.0 - distance / uLightRange[i], 0.0), 2.0);
        float diffuse = max(dot(normal, direction), 0.0);
        float spec = diffuse > 0.0 ? pow(max(dot(viewDir, reflect(-direction, normal)), 0.0), uShininess) * uSpecular : 0.0;
        float visibility = i == uShadowLight ? shadowFactor(normal, direction) : 1.0;
        result += (albedo * diffuse + vec3(spec)) * uLightColor[i] * attenuation * visibility;
    }
    if (uFogEnabled != 0) {
        float fogFactor = clamp((length(uViewPos - vFragPos) - uFogStart) / max(uFogEnd - uFogStart, 0.0001), 0.0, 1.0);
        result = mix(result, toLinear(uFogColor), fogFactor);
    }
    // LDR target: clamp highlights; the sRGB framebuffer encodes on write. No HDR/tone-mapping pass.
    // Discarding after all sampling keeps the screen-space derivatives of neighbouring pixels valid.
    if (uAlphaCutoff > 0.0 && alpha < uAlphaCutoff) discard;
    FragColor = vec4(clamp(result, 0.0, 1.0), uBlended != 0 ? alpha : 1.0);
}
