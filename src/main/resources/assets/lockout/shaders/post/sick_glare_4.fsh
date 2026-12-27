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
    /* Far too much light: everything bright runs, and the sun leaves spots behind. */
    float t = seconds();
    vec3 c = look(texCoord).rgb, bloom = vec3(0.0);
    for (int i = 0; i < 20; i++) {
        float a = float(i) * 2.4, r = sqrt(float(i) + 0.5) * 0.0145;
        vec3 s = look(texCoord + vec2(cos(a), sin(a) * OutSize.x / OutSize.y) * r).rgb;
        bloom += s * smoothstep(0.35, 0.95, luma(s));
    }
    bloom /= 20.0;
    vec3 hot = c * (1.0 + 0.45 * STRENGTH) + bloom * vec3(1.25, 1.12, 0.8) * (1.1 + 0.12 * sin(t * 2.0));
    hot = mix(hot, vec3(1.0, 0.96, 0.82), 0.18 * STRENGTH * smoothstep(0.0, 1.0, texCoord.y));
    fragColor = vec4(mix(c, min(hot, vec3(1.0)), STRENGTH), 1.0);
}
