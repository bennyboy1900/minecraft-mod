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
    vec2 cell = vec2(texCoord.x * 22.0, texCoord.y * 7.0 + t * 0.5 + hash(vec2(floor(texCoord.x * 22.0), 1.0)) * 7.0);
    vec2 inside = fract(cell) - 0.5;
    float drop = step(0.8, hash(floor(cell))) * smoothstep(0.24, 0.0, length(inside * vec2(1.0, 0.45)));
    vec3 c = look(texCoord + inside * drop * 0.05).rgb;
    c = mix(c, vec3(luma(c)) * vec3(0.8, 1.15, 0.45), 0.4 + 0.25 * edge());
    fragColor = vec4(c + drop * vec3(0.05, 0.1, 0.0), 1.0);
}
