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
    float t = seconds(), s = STRENGTH * STRENGTH * 0.6 + STRENGTH * 0.4;
    vec2 c = texCoord - 0.5;
    /* The picture rises and sinks like the stomach, and swims in slow waves. */
    vec2 uv = texCoord - c * (0.02 + 0.018 * sin(t * 1.5)) * s;
    uv += vec2(sin(t * 1.2 + texCoord.y * 6.5) + 0.4 * sin(t * 2.1 + texCoord.y * 15.0), cos(t * 1.0 + texCoord.x * 5.5)) * 0.0085 * s;
    float d = 0.007 * s * edge();
    vec3 a = look(uv).rgb, b = look(uv + vec2(sin(t * 0.8), cos(t * 0.65)) * 0.013 * s).rgb;
    vec3 col = mix(a, vec3(a.r, b.g, b.b), 0.45 * s);
    col.r = mix(col.r, look(uv + vec2(d, 0.0)).r, 0.5);
    float grey = luma(col);
    vec3 bile = mix(vec3(0.03, 0.10, 0.02), vec3(0.78, 1.0, 0.42), smoothstep(0.0, 0.95, grey));
    col = mix(col, bile, 0.52 * STRENGTH);
    float cloud = noise(vec2(texCoord.x * 5.0 + t * 0.12, texCoord.y * 4.0 - t * 0.2)) * 0.6 + noise(texCoord * 11.0 - t * 0.17) * 0.4;
    float rim = smoothstep(0.42, 1.0, edge() + (cloud - 0.5) * 0.32) * (0.85 + 0.15 * sin(t * 1.5));
    col = mix(col, vec3(0.20, 0.38, 0.07) * (0.55 + 0.6 * cloud), rim * 0.78 * STRENGTH);
    fragColor = vec4(col, 1.0);
}
