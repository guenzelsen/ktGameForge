#version 330 core

layout(location = 0) in vec3 position;

uniform mat4 uModel, uView, uProjection;
uniform vec3 uOffset;

void main() {
    gl_Position = uProjection * uView * uModel * vec4(position, 1.0);
    gl_Position.xy += uOffset.xy * gl_Position.w;
}
