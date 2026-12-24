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
    float t = seconds();
    vec2 c = (texCoord - 0.5) * vec2(OutSize.x / OutSize.y, 1.0);
    float r = dot(c, c);
    vec2 uv = 0.5 + c * (0.72 + 0.4 * r) / vec2(OutSize.x / OutSize.y, 1.0) / 0.92;
    /* a cheap camcorder: washed out, soft, noisy, with lines that slip */
    float slip = step(0.985, hash(vec2(floor(uv.y * 90.0), floor(t * 9.0)))) * 0.006;
    uv.x += slip + (noise(vec2(uv.y * 60.0, t * 8.0)) - 0.5) * 0.0014;
    float d = 0.0018 + 0.004 * r;
    vec3 col = vec3(look(uv + vec2(d, 0.0)).r, look(uv).g, look(uv - vec2(d, 0.0)).b);
    vec3 soft = (look(uv + vec2(0.0022, 0.0)).rgb + look(uv - vec2(0.0022, 0.0)).rgb + look(uv + vec2(0.0, 0.003)).rgb + look(uv - vec2(0.0, 0.003)).rgb) * 0.25;
    col = mix(col, soft, 0.5);
    col = mix(vec3(luma(col)), col, 0.82) * vec3(1.08, 1.02, 0.8);
    col = (1.0 - exp(-col * 1.75)) * 1.08 + 0.02;
    float grain = hash(floor(texCoord * OutSize * 0.6) + floor(t * 24.0) * 7.13) - 0.5;
    col += grain * (0.085 + 0.05 * (1.0 - luma(col)));
    col *= 0.965 + 0.035 * sin(texCoord.y * OutSize.y * 1.5);
    vec3 plain = look(texCoord).rgb;
    fragColor = vec4(mix(plain, col * (1.0 - 0.7 * smoothstep(0.62, 1.15, edge())), STRENGTH), 1.0);
}
