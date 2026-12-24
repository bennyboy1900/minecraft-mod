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

#define STRENGTH 0.833
vec3 turn(vec3 c, float a) {
    const vec3 k = vec3(0.57735);
    return c * cos(a) + cross(k, c) * sin(a) + k * dot(k, c) * (1.0 - cos(a));
}
void main() {
    float t = seconds();
    vec2 c = texCoord - 0.5;
    float breathe = sin(t * 0.9) * 0.012 * STRENGTH;
    vec2 uv = texCoord - c * (0.012 * STRENGTH + breathe * dot(c, c) * 4.0);
    /* surfaces crawl */
    vec2 q = texCoord * vec2(OutSize.x / OutSize.y, 1.0) * 9.0;
    vec2 crawl = vec2(noise(q + vec2(t * 0.5, 0.0)) - 0.5, noise(q + vec2(9.0, t * 0.45)) - 0.5);
    uv += crawl * 0.0095 * STRENGTH;
    vec3 col = look(uv).rgb;
    float g = luma(col);
    /* every colour becomes fuller, the shadows turn violet and the light golden */
    vec3 rich = mix(vec3(g), col, 1.85);
    rich = turn(rich, sin(t * 0.45 + g * 3.0 + texCoord.x * 2.0) * 0.42);
    rich += mix(vec3(0.10, 0.0, 0.16), vec3(0.13, 0.08, -0.03), smoothstep(0.1, 0.75, g)) * (0.8 + 0.2 * sin(t));
    vec3 glow = vec3(0.0);
    for (int i = 0; i < 16; i++) {
        float f = (float(i) + 0.5) / 16.0, a = float(i) * 2.39996;
        glow += max(look(uv + vec2(cos(a), sin(a) * OutSize.x / OutSize.y) * sqrt(f) * 0.018).rgb - 0.4, 0.0);
    }
    rich += glow / 16.0 * vec3(1.0, 0.75, 1.1) * 0.9;
    fragColor = vec4(mix(look(texCoord).rgb, max(rich, 0.0), STRENGTH), 1.0);
}
