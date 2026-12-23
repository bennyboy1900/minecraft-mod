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
    float size = max(7.0, floor(OutSize.y / 78.0));
    vec2 grid = texCoord * OutSize / vec2(size * 0.75, size);
    vec2 cell = floor(grid), inside = fract(grid);
    float g = luma(look((cell + 0.5) * vec2(size * 0.75, size) / OutSize).rgb);
    float soft = luma(look(texCoord).rgb);
    /* a made up sign per cell on 4 x 5 dots, which changes now and then */
    float turn = floor(t * (0.6 + 2.4 * hash(cell)) + hash(cell.yx) * 9.0);
    vec2 dot4 = floor(inside * vec2(5.0, 6.0));
    float sign = dot4.x < 4.0 && dot4.y < 5.0 ? step(0.45, hash(dot4 * 1.7 + cell * 3.1 + turn)) : 0.0;
    float speed = 5.0 + 9.0 * hash(vec2(cell.x, 2.0));
    float fall = fract((cell.y + t * speed) / 46.0 + hash(vec2(cell.x, 7.0)));
    float tail = pow(fall, 5.0);
    float head = smoothstep(0.975, 1.0, fall);
    float light = pow(clamp(g, 0.0, 1.0), 0.8);
    vec3 c = vec3(0.02, 0.1, 0.04) + vec3(0.12, 0.55, 0.22) * soft * 0.75;
    c += sign * (vec3(0.1, 0.95, 0.35) * (light * 0.62 + tail * 0.4) + vec3(0.75, 1.0, 0.85) * head * 0.8);
    fragColor = vec4(c, 1.0);
}
