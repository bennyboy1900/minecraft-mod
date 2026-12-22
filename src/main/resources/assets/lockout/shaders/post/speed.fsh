#version 330
#extension GL_ARB_separate_shader_objects : require

#moj_import <minecraft:globals.glsl>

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
    vec2 p = texCoord - 0.5;
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 8; i++) sum += look(texCoord - p * float(i) * 0.012 * smoothstep(0.1, 0.8, length(p) * 1.4)).rgb;
    float t = seconds();
    float angle = atan(p.y, p.x);
    float line = step(0.93, noise(vec2(angle * 26.0, floor(t * 22.0)))) * smoothstep(0.55, 1.0, edge());
    fragColor = vec4(sum / 8.0 + line * 0.22, 1.0);
}
