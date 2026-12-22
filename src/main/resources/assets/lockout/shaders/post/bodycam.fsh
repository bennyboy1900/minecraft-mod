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
    float aspect = OutSize.x / OutSize.y;
    vec2 p = (texCoord - 0.5) * 2.0;
    vec2 q = p * vec2(aspect, 1.0) / length(vec2(aspect, 1.0));
    float r2 = dot(q, q);
    /* wide lens: straight lines bend outwards */
    vec2 uv = 0.5 + 0.5 * p * (0.7 + 0.34 * r2);
    float d = 0.0035 * r2;
    vec3 c = vec3(look(uv + q * d).r, look(uv).g, look(uv - q * d).b);
    vec2 px = 1.2 / OutSize;
    vec3 soft = (look(uv + px).rgb + look(uv - px).rgb + look(uv + vec2(px.x, -px.y)).rgb + look(uv + vec2(-px.x, px.y)).rgb) * 0.25;
    c += (c - soft) * 0.55;
    c = pow(clamp(c, 0.0, 1.0), vec3(0.88));
    float g = luma(c);
    c = mix(vec3(g), c, 0.72) * vec3(0.95, 1.02, 1.0);
    c += (hash(floor(texCoord * OutSize * 0.6) + floor(t * 24.0)) - 0.5) * 0.055;
    c *= 1.0 - smoothstep(0.72, 1.02, sqrt(r2)) * 0.92;
    fragColor = vec4(c, 1.0);
}
