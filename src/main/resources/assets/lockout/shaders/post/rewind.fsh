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

void main() {
    float t = seconds();
    float y = texCoord.y;
    float line = floor(y * OutSize.y / 3.0);
    float shift = (hash(vec2(line, floor(t * 20.0))) - 0.5) * 0.004;
    /* bands of noise that run through the picture, as on a tape */
    for (int i = 0; i < 3; i++) {
        float band = fract(t * (0.35 + float(i) * 0.13) + float(i) * 0.37);
        shift += exp(-abs(y - band) * 60.0) * (0.03 * (hash(vec2(line, floor(t * 30.0))) - 0.35));
    }
    vec2 uv = vec2(texCoord.x + shift, y);
    vec3 c = vec3(look(uv + vec2(0.004, 0)).r, look(uv).g, look(uv - vec2(0.004, 0)).b);
    float g = luma(c);
    c = mix(vec3(g), c, 0.7) * vec3(0.95, 1.0, 1.12);
    for (int i = 0; i < 3; i++) {
        float band = fract(t * (0.35 + float(i) * 0.13) + float(i) * 0.37);
        c += exp(-abs(y - band) * 90.0) * step(0.55, hash(vec2(floor(texCoord.x * 160.0), line + floor(t * 40.0)))) * 0.55;
    }
    c *= 0.9 + 0.1 * sin(y * OutSize.y * 1.6);
    fragColor = vec4(c, 1.0);
}
