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

#define STRENGTH 0.917
vec3 turn(vec3 c, float a) {
    const vec3 k = vec3(0.57735);
    return c * cos(a) + cross(k, c) * sin(a) + k * dot(k, c) * (1.0 - cos(a));
}
void main() {
    float t = seconds();
    vec2 c = texCoord - 0.5;
    float r = length(c * vec2(OutSize.x / OutSize.y, 1.0)), a = atan(c.y, c.x);
    /* the picture flows in slow rings and leaves of a flower */
    vec2 flow = c / max(r, 0.05) * sin(r * 22.0 - t * 2.1 + sin(a * 6.0 + t * 0.7) * 1.4) * 0.0055;
    flow += vec2(noise(texCoord * 5.0 + t * 0.35), noise(texCoord * 5.0 + 40.0 - t * 0.3)) * 0.016 - 0.008;
    vec2 uv = texCoord + flow * STRENGTH;
    float split = (0.003 + 0.007 * r) * STRENGTH;
    vec3 col = vec3(look(uv + c * split * 3.0).r, look(uv).g, look(uv - c * split * 3.0).b);
    /* light leaves trails that run towards the edge */
    vec3 trail = vec3(0.0);
    for (int i = 1; i <= 8; i++) {
        vec3 s = look(uv - c * float(i) * 0.016 * STRENGTH).rgb;
        trail += turn(max(s - 0.42, 0.0), float(i) * 0.55 + t) * (1.0 - float(i) / 9.0);
    }
    float hue = sin(r * 5.0 - t * 1.3) * 1.1 + t * 0.55 + noise(texCoord * 3.0 + t * 0.2) * 2.4;
    float g = luma(col);
    vec3 wild = max(turn(mix(vec3(g), col, 1.9), hue * 0.85), 0.0);
    wild = mix(wild, max(turn(vec3(g * 1.5, g * 0.35, g * 0.6), hue * 1.6 + g * 5.0), 0.0), 0.34);
    /* contour lines in the dark parts breathe */
    float lines = smoothstep(0.42, 0.5, abs(fract(g * 7.0 - t * 0.35) - 0.5));
    wild += turn(vec3(0.5, 0.12, 0.3), hue * 2.0) * lines * 0.16;
    wild += abs(trail) * 0.28;
    fragColor = vec4(mix(look(texCoord).rgb, wild, STRENGTH), 1.0);
}
