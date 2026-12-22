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
    float frame = floor(t * 14.0);
    vec2 uv = texCoord + vec2(0.0, (hash(vec2(frame, 3.0)) - 0.5) * 0.004);
    float g = luma(look(uv).rgb);
    g = smoothstep(0.03, 0.92, g);
    g += (hash(texCoord * OutSize * 0.5 + frame) - 0.5) * 0.13;
    g *= 0.93 + 0.1 * hash(vec2(frame, 1.0));
    for (int i = 0; i < 3; i++) {
        float x = hash(vec2(floor(t * 3.0) + float(i) * 7.0, 9.0));
        if (abs(texCoord.x - x) < 0.0007) g += 0.16;
    }
    vec2 spot = vec2(hash(vec2(frame, 5.0)), hash(vec2(frame, 6.0)));
    if (hash(vec2(frame, 7.0)) > 0.75 && length((texCoord - spot) * vec2(OutSize.x / OutSize.y, 1.0)) < 0.012) g *= 0.25;
    g *= 1.0 - smoothstep(0.55, 1.0, edge()) * 0.85;
    vec2 c = abs(texCoord - 0.5);
    float corner = length(max(c - vec2(0.44, 0.43), 0.0));
    if (corner > 0.05) g = 0.0;
    fragColor = vec4(vec3(g) * vec3(1.04, 0.98, 0.86), 1.0);
}
