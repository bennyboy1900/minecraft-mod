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

#define STRENGTH 0.917
void main() {
    float t = seconds();
    vec2 uv = texCoord + vec2(sin(t * 1.3 + texCoord.y * 7.0), cos(t * 1.1 + texCoord.x * 6.0)) * 0.011 * STRENGTH;
    vec2 drift = vec2(sin(t * 0.8), cos(t * 0.63)) * 0.016 * STRENGTH;
    vec3 a = look(uv + drift).rgb;
    vec3 b = look(uv - drift).rgb;
    float d = (0.004 + 0.006 * edge()) * STRENGTH;
    vec3 c = vec3(look(uv + vec2(d, 0)).r, look(uv).g, look(uv - vec2(d, 0)).b);
    vec3 warm = mix(c, (a + b) * 0.5, 0.5) * vec3(1.08, 1.0, 0.86);
    fragColor = vec4(mix(c, warm, STRENGTH), 1.0);
}
