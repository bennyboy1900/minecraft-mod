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
    vec3 c = look(texCoord).rgb;
    float most = max(c.r, max(c.g, c.b)), least = min(c.r, min(c.g, c.b));
    /* how red something is: far more red than green and blue, orange counts, skin and wood do not */
    float red = smoothstep(0.47, 0.62, (c.r - max(c.b, c.g * 0.86)) / max(most, 0.06)) * smoothstep(0.1, 0.3, c.r);
    float g = luma(c);
    g = mix(g, smoothstep(0.02, 0.95, g), 0.6);
    g *= 1.0 - 0.45 * smoothstep(0.45, 1.0, edge());
    float beat = 0.9 + 0.1 * sin(seconds() * 5.0);
    vec3 loud = vec3(min(1.0, most * 1.35 + 0.12), c.g * 0.22, c.b * 0.14) * beat;
    vec3 grey = vec3(g) * vec3(0.93, 0.96, 1.0);
    fragColor = vec4(mix(c, mix(grey, loud, red), STRENGTH), 1.0);
}
