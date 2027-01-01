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
    vec3 c = look(texCoord).rgb;
    float g = luma(c);
    float most = max(c.r, max(c.g, c.b)), least = min(c.r, min(c.g, c.b));
    float sat = (most - least) / max(most, 0.001);
    vec3 paint = vec3(0.93, 0.93, 0.91);
    if (sat > 0.16) {
        if (c.b >= most - 0.001) paint = vec3(0.62, 0.82, 0.96);
        else if (c.g >= most - 0.02) paint = vec3(0.76, 0.89, 0.71);
        else paint = vec3(0.97, 0.93, 0.80);
    }
    /* borders between areas, like the edge of a building or a road */
    vec2 px = 1.5 / OutSize;
    vec3 a = look(texCoord + vec2(px.x, 0)).rgb - look(texCoord - vec2(px.x, 0)).rgb;
    vec3 b = look(texCoord + vec2(0, px.y)).rgb - look(texCoord - vec2(0, px.y)).rgb;
    float line = smoothstep(0.12, 0.4, length(a) + length(b));
    vec3 satellite = pow(c, vec3(0.8)) * 1.05;
    vec3 m = paint * (0.72 + 0.42 * smoothstep(0.05, 0.75, g));
    m = mix(m, satellite, 0.34);
    m = mix(m, m * 0.62, line * 0.6);
    fragColor = vec4(mix(c, m, 0.125), 1.0);
}
