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
    float t = seconds();
    vec2 p = texCoord - 0.5;
    float r = length(p * vec2(OutSize.x / OutSize.y, 1.0));
    float a = 0.05 * sin(t * 1.4) * (1.0 - smoothstep(0.0, 0.9, r));
    vec2 uv = 0.5 + mat2(cos(a), -sin(a), sin(a), cos(a)) * p * (1.0 - 0.02 * sin(r * 22.0 - t * 5.0));
    float d = 0.007 * r;
    vec3 c = vec3(look(uv + p * d * 2.0).r, look(uv).g, look(uv - p * d * 2.0).b);
    fragColor = vec4(c * vec3(0.92, 0.84, 1.1) * (1.0 - 0.4 * smoothstep(0.4, 1.0, r)), 1.0);
}
