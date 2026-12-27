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

#define STRENGTH 0.667
void main() {
    float t = seconds();
    /* Hot air, and the blood behind the eyes. */
    vec2 heat = vec2(noise(vec2(texCoord.x * 18.0, texCoord.y * 12.0 - t * 1.7)), noise(vec2(texCoord.x * 15.0 + 7.0, texCoord.y * 14.0 - t * 1.4))) - 0.5;
    vec2 uv = texCoord + heat * 0.009 * STRENGTH;
    float beat = pow(0.5 + 0.5 * sin(t * 5.6), 3.0);
    vec2 c = texCoord - 0.5;
    vec3 col = vec3(0.0);
    for (int i = 0; i < 5; i++) col += look(uv - c * float(i) * 0.0058 * edge() * STRENGTH).rgb;
    col /= 5.0;
    float bright = smoothstep(0.5, 1.0, luma(col));
    col = mix(col, col * vec3(1.16, 0.92, 0.78) + vec3(0.07, 0.015, 0.0), STRENGTH);
    col += vec3(0.16, 0.07, 0.01) * bright * STRENGTH;
    float rim = smoothstep(0.45, 1.02, edge() + 0.05 * beat + (noise(texCoord * 6.0 + t * 0.25) - 0.5) * 0.15);
    col = mix(col, vec3(0.66, 0.13, 0.04), rim * (0.56 + 0.16 * beat) * STRENGTH);
    /* Veins that swell with every beat. */
    float vein = 1.0 - smoothstep(0.0, 0.055, abs(noise(texCoord * vec2(9.0, 6.0) + noise(texCoord * 17.0) * 0.7) - 0.5));
    col = mix(col, vec3(0.42, 0.02, 0.03), vein * smoothstep(0.6, 1.05, edge()) * (0.35 + 0.35 * beat) * STRENGTH);
    fragColor = vec4(col, 1.0);
}
