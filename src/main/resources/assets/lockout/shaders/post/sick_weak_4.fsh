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
    float t = seconds();
    vec2 px = 1.0 / OutSize;
    float far = 0.6 + 2.2 * edge();
    vec3 sharp = look(texCoord).rgb, soft = vec3(0.0);
    for (int i = 0; i < 8; i++) { float a = float(i) * 0.7854; soft += look(texCoord + vec2(cos(a), sin(a)) * px * far * 2.4 * STRENGTH).rgb; }
    vec3 col = mix(sharp, soft / 8.0, 0.8 * STRENGTH);
    col = mix(col, vec3(luma(col)) * vec3(0.96, 0.94, 1.06), 0.55 * STRENGTH);
    /* Heavy lids from above and below. */
    float lid = abs(texCoord.y - 0.5) * 2.0 + pow(abs(texCoord.x - 0.5) * 2.0, 2.0) * 0.28;
    float heavy = 0.05 * sin(t * 0.9);
    col *= 1.0 - 0.8 * STRENGTH * smoothstep(0.72 - heavy, 1.18, lid);
    fragColor = vec4(col, 1.0);
}
