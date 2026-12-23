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
    vec2 px = 1.0 / OutSize;
    float away = abs(texCoord.y - 0.47);
    float blur = smoothstep(0.09, 0.42, away) * 0.0135 * STRENGTH;
    vec3 sum = vec3(0.0); float weight = 0.0;
    for (int i = 0; i < 36; i++) {
        float f = (float(i) + 0.5) / 36.0, a = float(i) * 2.39996;
        vec2 o = vec2(cos(a), sin(a) * OutSize.x / OutSize.y) * sqrt(f) * blur;
        vec3 s = look(texCoord + o).rgb;
        /* bright spots grow to discs, like through a real lens */
        float w = 1.0 + 4.0 * smoothstep(0.75, 1.0, luma(s));
        sum += s * w; weight += w;
    }
    vec3 c = sum / weight;
    float g = luma(c);
    vec3 paint = mix(vec3(g), c, 1.55);
    paint = mix(paint, smoothstep(0.0, 0.92, paint), 0.55) * vec3(1.05, 1.02, 0.97) + 0.015;
    fragColor = vec4(mix(c, paint, STRENGTH) * (1.0 - 0.25 * STRENGTH * smoothstep(0.6, 1.0, edge())), 1.0);
}
