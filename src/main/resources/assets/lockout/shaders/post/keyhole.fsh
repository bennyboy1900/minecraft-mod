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
    vec2 p = (texCoord - vec2(0.5 + 0.02 * sin(t * 0.9), 0.52 + 0.015 * cos(t * 1.3))) * vec2(OutSize.x / OutSize.y, 1.0);
    float r = 0.21 + 0.03 * sin(t * 0.7);
    float head = length(p) - r;
    float neck = max(abs(p.x) - 0.055 - max(0.0, -p.y - r * 0.6) * 0.32, max(p.y, -p.y - 0.46));
    float d = min(head, neck);
    float open = 1.0 - smoothstep(0.0, 0.012, d);
    float rim = exp(-abs(d) * 90.0);
    vec3 metal = vec3(0.55, 0.42, 0.2) * rim * (0.6 + 0.4 * noise(texCoord * 40.0));
    vec3 wood = vec3(0.035, 0.024, 0.017) * (0.6 + 0.8 * noise(texCoord * vec2(6.0, 90.0)));
    fragColor = vec4(mix(wood, look(texCoord).rgb, open) + metal, 1.0);
}
