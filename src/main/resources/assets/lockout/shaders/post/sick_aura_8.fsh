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
    /* What many people see before the pain comes: a ring of shimmering zigzags that grows around a blind spot. */
    float t = seconds();
    vec2 c = (texCoord - vec2(0.56, 0.53)) * vec2(OutSize.x / OutSize.y, 1.0);
    float a = atan(c.y, c.x), r = length(c);
    float zig = abs(fract(a * 3.5 + floor(t * 5.0) * 0.13) - 0.5) * 2.0;
    float ring = 0.40 + 0.10 * sin(t * 0.35) + 0.065 * zig;
    float line = smoothstep(0.034, 0.012, abs(r - ring)) * smoothstep(-0.6, 0.5, cos(a - 0.5 - t * 0.12));
    float inner = smoothstep(0.022, 0.008, abs(r - ring + 0.045)) * smoothstep(-0.3, 0.6, cos(a - 0.5 - t * 0.12));
    vec2 uv = texCoord + vec2(cos(a), sin(a)) * line * 0.02 * STRENGTH;
    float d = 0.0055 * STRENGTH * (0.3 + edge());
    vec3 col = vec3(look(uv + vec2(d, 0.0)).r, look(uv).g, look(uv - vec2(d, 0.0)).b);
    float flick = step(0.5, fract(a * 7.0 + t * 6.0));
    vec3 shine = 0.55 + 0.45 * cos(vec3(0.0, 2.1, 4.2) + a * 5.0 + t * 7.0);
    col = mix(col, mix(vec3(0.05), shine * 1.15, flick), line * 0.72 * STRENGTH);
    col = mix(col, vec3(1.0), inner * 0.4 * STRENGTH);
    col = mix(col, vec3(luma(col)), 0.25 * STRENGTH);
    col = mix(col, vec3(0.26, 0.03, 0.12), smoothstep(0.5, 1.05, edge()) * 0.75 * STRENGTH);
    fragColor = vec4(col, 1.0);
}
