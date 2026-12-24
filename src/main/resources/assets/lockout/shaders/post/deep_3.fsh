#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:globals.glsl>

uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(location = 0) out vec4 fragColor;

float seconds() { return GameTime * 1200.0; }
float luma(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }
float hash(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}
/* 0 in the middle of the picture, 1 in the corners */
float edge() { vec2 c = texCoord - 0.5; return clamp(length(c) * 1.414, 0.0, 1.0); }
vec4 look(vec2 uv) { return texture(InSampler, clamp(uv, 0.0, 1.0)); }

#define STRENGTH 0.75
void main() {
    float t = seconds();
    vec2 uv = texCoord + vec2(sin(t * 1.1 + texCoord.y * 11.0) + 0.5 * sin(t * 1.9 + texCoord.y * 23.0), cos(t * 0.9 + texCoord.x * 9.0)) * 0.0021 * STRENGTH;
    vec3 c = look(uv).rgb;
    /* water eats the red first */
    vec3 sea = c * vec3(0.46, 0.93, 1.08) + vec3(0.0, 0.03, 0.06);
    /* the moving net of light on the ground, brightest on bright things */
    vec2 p = texCoord * vec2(OutSize.x / OutSize.y, 1.0) * 7.0;
    float net = 0.0;
    for (int i = 0; i < 3; i++) {
        float k = float(i);
        p += vec2(sin(p.y * 1.3 + t * 0.7 + k), cos(p.x * 1.2 - t * 0.6 + k * 2.0)) * 0.55;
        net += 1.0 / (1.0 + 34.0 * abs(sin(p.x) * cos(p.y)));
    }
    net = pow(net / 3.0, 1.7) * smoothstep(0.15, 0.7, luma(c));
    sea += vec3(0.22, 0.42, 0.42) * net;
    sea *= 1.0 - 0.45 * smoothstep(0.5, 1.0, edge());
    fragColor = vec4(mix(c, sea, STRENGTH), 1.0);
}
