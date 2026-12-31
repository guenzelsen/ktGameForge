#version 330 core
in vec2 vTexCoord;
uniform sampler2D texture1;
uniform float uOpacity;
uniform float uAlphaCutoff; // above 0 for masked surfaces, which cast cut-out shadows

void main() {
    if (uAlphaCutoff > 0.0 && texture(texture1, vTexCoord).a * uOpacity < uAlphaCutoff) discard;
}
