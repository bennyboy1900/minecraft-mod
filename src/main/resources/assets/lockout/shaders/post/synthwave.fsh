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
    vec2 px = 1.4 / OutSize;
    vec3 c = look(texCoord).rgb;
    float gx = luma(look(texCoord + vec2(px.x, 0)).rgb) - luma(look(texCoord - vec2(px.x, 0)).rgb);
    float gy = luma(look(texCoord + vec2(0, px.y)).rgb) - luma(look(texCoord - vec2(0, px.y)).rgb);
    float line = smoothstep(0.03, 0.2, length(vec2(gx, gy)));
    float g = luma(c);
    vec3 night = mix(vec3(0.06, 0.01, 0.16), vec3(0.5, 0.08, 0.5), g);
    night = mix(night, vec3(1.0, 0.45, 0.35), smoothstep(0.6, 1.0, g) * 0.75);
    night = mix(night, c, 0.22);
    vec3 neon = mix(vec3(1.0, 0.18, 0.75), vec3(0.1, 0.9, 1.0), 0.5 + 0.5 * sin(texCoord.x * 5.0 + texCoord.y * 3.0 + t * 0.9));
    night += neon * line * 0.95;
    night *= 0.93 + 0.07 * sin(texCoord.y * OutSize.y * 1.5708);
    fragColor = vec4(night * (1.0 - 0.35 * smoothstep(0.55, 1.0, edge())), 1.0);
}
