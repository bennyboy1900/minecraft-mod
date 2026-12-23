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

vec3 heat(float v) {
    vec3 c = mix(vec3(0.02, 0.0, 0.14), vec3(0.32, 0.03, 0.55), smoothstep(0.0, 0.28, v));
    c = mix(c, vec3(0.9, 0.18, 0.28), smoothstep(0.25, 0.52, v));
    c = mix(c, vec3(1.0, 0.64, 0.1), smoothstep(0.5, 0.75, v));
    return mix(c, vec3(1.0, 0.98, 0.8), smoothstep(0.75, 1.0, v));
}
void main() {
    float t = seconds();
    vec2 px = 1.5 / OutSize;
    vec3 a = look(texCoord).rgb;
    vec3 soft = (a + look(texCoord + vec2(px.x, 0)).rgb + look(texCoord - vec2(px.x, 0)).rgb + look(texCoord + vec2(0, px.y)).rgb + look(texCoord - vec2(0, px.y)).rgb) / 5.0;
    /* sky and water are cold, everything red is hot */
    float v = luma(soft) * 0.62 + (soft.r - soft.b) * 0.55 + 0.1;
    v += (hash(floor(texCoord * OutSize * 0.5) + floor(t * 20.0)) - 0.5) * 0.045;
    vec3 c = heat(clamp(v, 0.0, 1.0));
    /* the outline of living things is white and stays white */
    float white = smoothstep(0.93, 1.0, min(a.r, min(a.g, a.b)));
    c = mix(c, vec3(1.0), white * 0.8);
    c *= 0.96 + 0.04 * sin(texCoord.y * OutSize.y * 1.2);
    fragColor = vec4(c, 1.0);
}
