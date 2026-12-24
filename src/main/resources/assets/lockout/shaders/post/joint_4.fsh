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
    float t = seconds();
    vec2 uv = texCoord + vec2(sin(t * 0.5 + texCoord.y * 3.0), cos(t * 0.43 + texCoord.x * 3.0)) * 0.004 * STRENGTH;
    vec3 c = look(uv).rgb;
    vec3 soft = vec3(0.0);
    for (int i = 0; i < 24; i++) {
        float f = (float(i) + 0.5) / 24.0, a = float(i) * 2.39996;
        soft += look(uv + vec2(cos(a), sin(a) * OutSize.x / OutSize.y) * sqrt(f) * 0.011).rgb;
    }
    soft /= 24.0;
    /* bright things glow into their surroundings */
    vec3 dream = mix(c, soft, 0.45) + max(soft - 0.45, 0.0) * 0.55;
    dream *= vec3(1.07, 1.03, 0.86);
    dream = mix(dream, vec3(luma(dream)) * vec3(0.95, 1.05, 0.9), 0.12);
    fragColor = vec4(mix(c, dream, STRENGTH), 1.0);
}
