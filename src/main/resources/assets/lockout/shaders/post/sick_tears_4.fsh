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

#define STRENGTH 0.333
void main() {
    /* Watery eyes: the picture swims at the bottom, and drops run down. */
    float t = seconds();
    vec2 uv = texCoord;
    float low = smoothstep(0.75, 0.0, texCoord.y);
    uv += vec2(sin(texCoord.y * 26.0 + t * 1.7) + sin(texCoord.x * 19.0 - t * 1.1), cos(texCoord.x * 23.0 + t * 1.4)) * 0.0042 * low * STRENGTH;
    float wet = 0.0;
    for (int i = 0; i < 6; i++) {
        float k = float(i), x = fract(hash(vec2(k, 3.0)) + floor(t * 0.16 + k * 0.37) * 0.31), y = 1.1 - fract(t * 0.16 + k * 0.37) * 1.4;
        vec2 p = (texCoord - vec2(x + 0.006 * sin(y * 30.0 + k), y)) * vec2(OutSize.x / OutSize.y, 1.0);
        float drop = smoothstep(0.030, 0.0, length(p * vec2(1.0, 0.7))), trail = smoothstep(0.011, 0.0, abs(p.x)) * step(0.0, p.y) * smoothstep(0.32, 0.0, p.y);
        uv -= p * (drop * 1.4 + trail * 0.5) * STRENGTH;
        wet += drop + trail * 0.35;
    }
    vec3 col = look(uv).rgb, soft = vec3(0.0);
    for (int i = 0; i < 6; i++) { float a = float(i) * 1.047; soft += look(uv + vec2(cos(a), sin(a)) * 0.0042 * (0.25 + low)).rgb; }
    col = mix(col, soft / 6.0, 0.7 * STRENGTH);
    col += vec3(0.10, 0.12, 0.13) * wet * STRENGTH;
    col = mix(col, vec3(0.86, 0.36, 0.34), smoothstep(0.62, 1.1, edge()) * 0.4 * STRENGTH);
    fragColor = vec4(col, 1.0);
}
