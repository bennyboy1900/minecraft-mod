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

#define STRENGTH 0.25
void main() {
    vec3 c = look(texCoord).rgb;
    /* bright things bloom a little, like light on polished plastic */
    vec3 bloom = vec3(0.0);
    vec2 px = 1.0 / OutSize;
    for (int i = 0; i < 12; i++) {
        float a = float(i) * 0.5236, r = i % 2 == 0 ? 3.0 : 6.5;
        vec3 near = look(texCoord + vec2(cos(a), sin(a)) * r * px * OutSize.y / 720.0).rgb;
        bloom += max(near - 0.62, vec3(0.0));
    }
    float grey = dot(c, vec3(0.299, 0.587, 0.114));
    vec3 toy = mix(vec3(grey), c, 1.38);
    toy = mix(toy, toy * toy * (3.0 - 2.0 * toy), 0.35) + bloom / 12.0 * 0.9;
    fragColor = vec4(mix(c, toy, STRENGTH), 1.0);
}
