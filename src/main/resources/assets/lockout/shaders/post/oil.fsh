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
    /* Kuwahara: of four areas around a point the calmest one gives the colour, which looks like strokes of a brush */
    vec2 px = max(1.0, OutSize.y / 380.0) / OutSize;
    float best = 1e9;
    vec3 c = vec3(0.0);
    for (int q = 0; q < 4; q++) {
        vec2 way = vec2(q % 2 == 0 ? -1.0 : 1.0, q < 2 ? -1.0 : 1.0);
        vec3 sum = vec3(0.0), squares = vec3(0.0);
        for (int x = 0; x <= 4; x++) for (int y = 0; y <= 4; y++) {
            vec3 s = look(texCoord + vec2(x, y) * way * px).rgb;
            sum += s;
            squares += s * s;
        }
        sum /= 25.0;
        vec3 spread = abs(squares / 25.0 - sum * sum);
        float v = spread.r + spread.g + spread.b;
        if (v < best) { best = v; c = sum; }
    }
    float g = luma(c);
    c = mix(vec3(g), c, 1.45) * vec3(1.05, 1.0, 0.92);
    /* relief of the paint and the canvas below it */
    float relief = luma(look(texCoord + px * 2.0).rgb) - luma(look(texCoord - px * 2.0).rgb);
    vec2 cloth = texCoord * OutSize / max(2.0, OutSize.y / 360.0);
    float canvas = 0.5 + 0.25 * sin(cloth.x * 3.14159) + 0.25 * sin(cloth.y * 3.14159);
    c += clamp(relief, -0.25, 0.25) * 0.28 + (canvas - 0.5) * 0.05;
    c *= 1.0 - 0.3 * smoothstep(0.6, 1.0, edge());
    fragColor = vec4(c, 1.0);
}
