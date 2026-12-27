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
    float t = floor(seconds() * 24.0);
    float row = floor(texCoord.y * 90.0);
    float tear = step(1.0 - 0.32 * STRENGTH, hash(vec2(floor(texCoord.y * 14.0), t)));
    float shift = (hash(vec2(row, t)) - 0.5) * (0.012 + 0.11 * tear) * STRENGTH * STRENGTH;
    float split = 0.007 * STRENGTH;
    vec2 uv = vec2(fract(texCoord.x + shift), texCoord.y);
    vec3 c = vec3(look(uv + vec2(split, 0.0)).r, look(uv).g, look(uv - vec2(split, 0.0)).b);
    vec2 cell = floor(texCoord * vec2(OutSize.x / OutSize.y, 1.0) * 260.0);
    float snow = hash(cell + vec2(t * 7.0, t * 3.0));
    float amount = clamp(STRENGTH * STRENGTH * 0.72 + tear * STRENGTH * 0.25 + step(0.985 - 0.03 * STRENGTH, snow) * 0.5 * STRENGTH, 0.0, 0.94);
    float roll = smoothstep(0.12, 0.0, abs(fract(texCoord.y + seconds() * 0.35) - 0.5)) * 0.16 * STRENGTH;
    c = mix(c, vec3(snow * 0.72), amount) + roll;
    fragColor = vec4(c, 1.0);
}
