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
    /* Neon drops run down the eyes, and slime creeps in from the top. Only as long as one really stands in the rain. */
    float t = seconds();
    vec2 uv = floor(texCoord * vec2(320.0, 180.0)) / vec2(320.0, 180.0);
    vec2 shift = vec2(0.0);
    float drop = 0.0, trail = 0.0;
    for (int i = 0; i < 2; i++) {
        vec2 many = i == 0 ? vec2(17.0, 4.0) : vec2(29.0, 6.0);
        float row = floor(uv.x * many.x);
        float fall = 0.35 + 0.5 * hash(vec2(row, 3.0 + float(i)));
        vec2 cell = vec2(uv.x * many.x, uv.y * many.y + t * fall + hash(vec2(row, 1.0)) * 7.0);
        vec2 p = fract(cell) - 0.5;
        float there = step(0.8, hash(floor(cell) + float(i) * 9.0));
        float d = there * smoothstep(0.26, 0.12, length(vec2(p.x, (p.y + 0.3) * 0.5)));
        drop = max(drop, d);
        trail = max(trail, there * smoothstep(0.1, 0.03, abs(p.x)) * smoothstep(-0.3, 0.45, p.y) * (1.0 - smoothstep(0.3, 0.5, p.y)));
        shift += p * d * 0.05;
    }
    vec3 plain = look(texCoord).rgb;
    vec3 c = look(texCoord - shift * STRENGTH).rgb;
    vec3 neon = vec3(0.32, 1.0, 0.08);
    float x = uv.x * 14.0;
    float slime = 0.015 + 0.06 * noise(vec2(x, t * 0.15)) + 0.035 * noise(vec2(x * 3.1, 4.0 + t * 0.1));
    float hang = smoothstep(slime, slime - 0.012, 1.0 - uv.y);
    float rim = hang * smoothstep(slime - 0.05, slime, 1.0 - uv.y);
    c = mix(c, vec3(luma(c)) * vec3(0.7, 1.25, 0.4), 0.18 + 0.3 * edge());
    c += neon * (0.32 * drop + 0.16 * trail + 0.14 * pow(edge(), 3.0));
    c = mix(c, neon * (0.45 + 0.5 * rim + 0.25 * noise(uv * vec2(40.0, 22.0) + t * 0.3)), 0.72 * hang);
    fragColor = vec4(mix(plain, c, STRENGTH), 1.0);
}
