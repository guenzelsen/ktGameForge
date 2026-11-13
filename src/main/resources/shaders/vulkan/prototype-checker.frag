#version 450

layout(location = 0) in vec2 inUv;
layout(location = 0) out vec4 outColor;

void main() {
    ivec2 tile = ivec2(floor(inUv * 8.0));
    bool lightTile = ((tile.x + tile.y) & 1) == 0;
    outColor = lightTile ? vec4(0.92, 0.75, 0.40, 1.0) : vec4(0.16, 0.30, 0.48, 1.0);
}
