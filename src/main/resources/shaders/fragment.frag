#version 330 core
in vec2 vTexCoord;
in vec3 vNormal;
in vec3 vFragPos;
out vec4 FragColor;
uniform sampler2D texture1;
uniform sampler2D uShadow;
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

vec3 toLinear(vec3 c) { return mix(c / 12.92, pow((c + 0.055) / 1.055, vec3(2.4)), step(vec3(0.04045), c)); }
vec3 toSrgb(vec3 c) { return mix(c * 12.92, 1.055 * pow(c, vec3(1.0 / 2.4)) - 0.055, step(vec3(0.0031308), c)); }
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
void main() {
    // Texture uploads and editor colors are sRGB; all light arithmetic is linear.
    vec3 albedo = toLinear(texture(texture1, vTexCoord).rgb) * toLinear(uColor);
    vec3 normal = normalize(vNormal);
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
    // LDR target: clamp highlights, encode exactly once. No HDR/tone-mapping pass.
    FragColor = vec4(toSrgb(clamp(result, 0.0, 1.0)), 1.0);
}
