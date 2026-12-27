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

#define STRENGTH 0.583
void main() {
    float t = seconds();
    vec2 uv = texCoord + vec2(sin(t * 46.0), cos(t * 39.0)) * 0.0008 * STRENGTH;
    vec3 col = look(uv).rgb;
    float grey = luma(col);
    col = mix(col, mix(vec3(grey), col, 0.62) * vec3(0.88, 0.98, 1.14), STRENGTH);
    float e = edge(), ice = noise(texCoord * vec2(26.0, 16.0)) * 0.55 + noise(texCoord * vec2(61.0, 38.0)) * 0.45;
    float rim = smoothstep(0.62, 1.05, e + (ice - 0.5) * 0.34);
    col = mix(col, vec3(0.74, 0.88, 1.0), rim * 0.55 * STRENGTH);
    fragColor = vec4(col, 1.0);
}
